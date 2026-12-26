# Build from the repository root:
# docker build -f deploy/railway/frontend.Dockerfile .
FROM node:24.24.0-alpine3.24@sha256:0a86784c21bbebb1d901d01fcfb06659da580c0d7e81a712d93e4fa2fb3a89f0 AS build
WORKDIR /workspace
ADD --checksum=sha256:5dbb86c71d07a1957f2e90734092dd6a58bdcd9ebc2d8d41ca1c6e6a21d364e1 https://registry.npmjs.org/npm/-/npm-12.0.2.tgz /tmp/npm.tgz
RUN rm -rf /usr/local/lib/node_modules/npm \
    && mkdir -p /usr/local/lib/node_modules/npm \
    && tar -xzf /tmp/npm.tgz -C /usr/local/lib/node_modules/npm --strip-components=1 \
    && ln -sf ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
    && ln -sf ../lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx \
    && npm --version \
    && rm -f /tmp/npm.tgz
COPY SourceCode/cecsmsui-vue/package.json SourceCode/cecsmsui-vue/package-lock.json ./
RUN npm ci --ignore-scripts
COPY SourceCode/cecsmsui-vue/ ./
RUN npm run build

FROM nginx:1.30.9-alpine3.24-slim@sha256:2192246648c6f5e77d39051cc572201eca0eb006a4bad0347eeab4768415b682 AS runtime
COPY deploy/railway/nginx.conf.template /etc/nginx/nginx.conf.template
COPY deploy/railway/frontend-entrypoint.sh /usr/local/bin/silverpilot-frontend
COPY --from=build /workspace/dist /usr/share/nginx/html
RUN chmod 0755 /usr/local/bin/silverpilot-frontend \
    && chown -R nginx:nginx /usr/share/nginx/html /var/cache/nginx /var/log/nginx
ENV PORT=8080 \
    SILVERPILOT_BACKEND_HOST=backend.railway.internal
USER nginx
EXPOSE 8080
ENTRYPOINT ["/usr/local/bin/silverpilot-frontend"]
