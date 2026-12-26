# SilverPilot quick start and web API

SilverPilot helps residents find community activities, book services and order meals. An assistant can propose a booking. The signed-in resident decides whether to confirm it. Use fictional information in the [public demo](https://silverpilot.up.railway.app/login). The shared accounts can browse and ask questions. They cannot change business records. Use an isolated installation to test writes.

## Run a local copy

On Windows, start Docker Desktop with Compose and use Git and PowerShell from a terminal. The first build needs network access.

```powershell
git clone https://github.com/LeiQingliang/silverpilot.git
cd silverpilot
.\start-docker.cmd
```

Open the login URL printed after `[READY]`. The default is [localhost on port 8082](http://127.0.0.1:8082/login). A new local database accepts the resident credentials in the [demo section](../README.md#在线体验). Enter the displayed challenge yourself. Existing volumes retain their accounts. The launcher creates a local `.env.docker` file. Keep it private. Browsing does not require a model key. Only configure a model on the server, following the [provider guide](LLM_PROVIDER_INTEGRATION.md).

```powershell
$site = 'http://127.0.0.1:8082'
(Invoke-RestMethod "$site/healthz").Trim()
(Invoke-RestMethod "$site/api/actuator/health").status
```

Expect `ok` from the web server and `UP` from the application. If only the first check succeeds, inspect service readiness with `.\scripts\docker-dev.ps1 status`. Run `.\stop-project.cmd` to stop the stack and keep its database, cache and upload volumes.

## Web interface

The browser uses same-origin URLs. The proxy removes `/api` before forwarding to Spring Boot. After sign-in send `Authorization: Bearer <token>` on protected requests. Keep credentials, challenge answers, session tokens and confirmation links out of logs, examples and issue reports.

| Request | Input | Output |
| --- | --- | --- |
| `GET /api/user/getVerificationCode/{key}` | A new challenge ID using 1–64 letters, digits, underscores or hyphens | A JPEG image. Use the same ID for the next sign-in or registration attempt. |
| `POST /api/user/login/{key}` | Form body with `loginName`, `password` and `code` | Check `code` and `msg`. On success, `code` is 200 and `result.token` holds the session token. |
| `PUT /api/user/register` | JSON with `username`, `password`, `name`, `telephone`, `idNum`, `captchaId` and `verificationCode`. Optional fields include `sex` and `address`. | The response contains a business code, message and result. Registration creates a resident account. Sign in separately. |
| `GET /api/activity/selectById/{id}` | Positive activity ID | Inspect `code` before reading the activity in `result`. |
| `GET /api/chat/status` | Session token | Provider availability, knowledge readiness and supported capabilities. |
| `POST /api/chat` | JSON with `messages` and an optional `provider` | Check `success`, `reply`, `error`, `trace`, `run` and any `pendingAction`. |
| `GET /api/chat/actions?limit=10` | Optional record count | The caller's action history in `actions` and the request outcome in `success`. |
| `POST /api/chat/actions/{token}/confirm` or `/cancel` | The pending action's `confirmationToken` and the same user's session | Check `success` and `action.status`. Cancelling a pending proposal leaves existing orders alone. |
| `POST /api/chat/care-plan` | JSON with `needs` and optional `provider` | A summary, urgency, recommendations and safety information. No booking is made. |

New usernames contain 5–32 ASCII letters, digits or underscores and must not look like a phone number. New passwords need at least eight characters, must contain non-whitespace text and must fit in 72 UTF-8 bytes. Login also accepts the existing six-character demo passwords.

### Read-only chat example

Send this JSON body to `POST /api/chat` in an authenticated session. The prompt asks which activities are available.

```json
{
  "messages": [
    {"role": "user", "content": "有哪些可以参加的社区活动？"}
  ],
  "provider": "auto"
}
```

Send 1 to 30 messages with `user` or `assistant` roles. End with the current user's message. Each message must have nonblank content of at most 4,000 UTF-16 code units. A chat response may include tool results, a request for clarification or a safety message. If `run.status` is `WAITING_CONFIRMATION` and `pendingAction.status` is `PENDING`, display the summary and wait for the resident's decision. Check the action history and the actual order if the connection fails during confirmation. Do not create a second booking to resolve an ambiguous result.

An HTTP 200 response can carry a business error. Code 108 during login means the challenge was incorrect or expired. Obtain a fresh challenge. HTTP 401 calls for sign-in, 403 means the operation is not allowed and 429 means the caller should wait. Honor `Retry-After` when present. Keep automated write tests in a disposable environment.

The optional [MCP integration](../workbuddy/README.md) uses separate authentication and exposes read-only tools. The [architecture](ARCHITECTURE.md) covers user identity, actions and tool execution.

## Tests and contributions

Match Java, Node.js and npm to [runtime-versions.json](../runtime-versions.json). Install Python 3.12 and PowerShell 7. From the repository root run the following in PowerShell.

```powershell
Push-Location SourceCode\cecsmsui-vue
npm ci
Pop-Location
.\scripts\verify-publication-safety.ps1
.\scripts\verify-project.ps1
```

The [CI workflow](../.github/workflows/ci.yml) also runs service-specific tests against MySQL and Redis. When reporting a failure, include the revision, environment, expected behavior and a minimal example using fictional records.

English and Chinese reports are welcome. Use [Issues](https://github.com/LeiQingliang/silverpilot/issues/new/choose) for bugs and improvements, [Discussions](https://github.com/LeiQingliang/silverpilot/discussions) for questions and [private reporting](https://github.com/LeiQingliang/silverpilot/security/advisories/new) for suspected vulnerabilities. Read the [contribution guide](../CONTRIBUTING.md) and [review policy](../GOVERNANCE.md) before opening a pull request. Include automated tests for significant features, record the checks you ran and identify any untested behavior.
