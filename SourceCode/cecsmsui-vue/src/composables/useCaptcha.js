import { computed, ref } from 'vue'

// The server accepts 1–64 URL-safe characters. Keep 128 random bits including leading zeros.
export function useCaptcha(apiUrl, randomSource = globalThis.crypto) {
  const captchaId = ref('')
  const captchaLoading = ref(false)
  const captchaError = ref('')
  const submitting = ref(false)
  const captchaUrl = computed(() => captchaId.value
    ? apiUrl('/user/getVerificationCode/' + captchaId.value)
    : '')
  const captchaReady = computed(() => Boolean(captchaId.value && !captchaLoading.value && !captchaError.value))

  function renewCaptcha() {
    if (submitting.value) return
    captchaId.value = ''
    captchaLoading.value = false
    captchaError.value = ''
    try {
      const bytes = randomSource.getRandomValues(new Uint8Array(16))
      captchaId.value = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
      captchaLoading.value = true
    } catch {
      captchaError.value = '无法安全生成验证码标识，请更新浏览器后重试'
    }
  }

  function onCaptchaLoad() {
    captchaLoading.value = false
  }

  function onCaptchaError() {
    captchaLoading.value = false
    captchaError.value = '加载失败，点击重试'
  }

  // Only a request to the server consumes a challenge. Keep it on local field errors.
  async function beginSubmission(form) {
    if (!form || submitting.value || !captchaReady.value) return ''
    const challenge = captchaId.value
    const valid = await form.validate().catch(() => false)
    if (!valid || submitting.value || !captchaReady.value || challenge !== captchaId.value) return ''
    submitting.value = true
    return challenge
  }

  renewCaptcha()
  return {
    captchaId, captchaUrl, captchaLoading, captchaError, captchaReady,
    renewCaptcha, onCaptchaLoad, onCaptchaError, submitting, beginSubmission
  }
}
