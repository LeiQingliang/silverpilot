import assert from 'node:assert/strict'
import test from 'node:test'
import { useCaptcha } from '../src/composables/useCaptcha.js'

const url = path => '/api' + path

test('a 128-bit challenge ID preserves zero bytes and waits for the image', () => {
  const random = {
    getRandomValues(bytes) {
      assert.ok(bytes instanceof Uint8Array)
      assert.equal(bytes.length, 16)
      bytes[15] = 255
      return bytes
    }
  }
  const state = useCaptcha(url, random)
  assert.equal(state.captchaId.value, '00'.repeat(15) + 'ff')
  assert.equal(state.captchaUrl.value, '/api/user/getVerificationCode/' + state.captchaId.value)
  assert.equal(state.captchaLoading.value, true)
  assert.equal(state.captchaReady.value, false)
  state.onCaptchaLoad()
  assert.equal(state.captchaLoading.value, false)
  assert.equal(state.captchaReady.value, true)
})

test('a refresh replaces the challenge and image failures block submission', () => {
  const state = useCaptcha(url)
  const first = state.captchaId.value
  assert.match(first, /^[a-f0-9]{32}$/)
  state.onCaptchaError()
  assert.equal(state.captchaReady.value, false)
  assert.ok(state.captchaError.value)
  state.renewCaptcha()
  assert.notEqual(first, state.captchaId.value)
  assert.equal(state.captchaError.value, '')
  assert.equal(state.captchaReady.value, false)
  state.onCaptchaLoad()
  assert.equal(state.captchaReady.value, true)
})

test('local validation failures preserve a ready challenge for correction', async () => {
  const state = useCaptcha(url)
  state.onCaptchaLoad()
  const current = state.captchaId.value
  assert.equal(await state.beginSubmission({ validate: async () => false }), '')
  assert.equal(await state.beginSubmission({ validate: async () => { throw new Error('invalid') } }), '')
  assert.equal(state.captchaId.value, current)
  assert.equal(state.captchaReady.value, true)
  assert.equal(state.submitting.value, false)
  assert.equal(await state.beginSubmission({ validate: async () => true }), current)
})

test('only one submission can claim a challenge even during overlapping validation', async () => {
  const state = useCaptcha(url)
  const form = { validate: async () => true }
  assert.equal(await state.beginSubmission(form), '')
  state.onCaptchaLoad()
  const current = state.captchaId.value
  const results = await Promise.all([state.beginSubmission(form), state.beginSubmission(form)])
  assert.deepEqual(results.filter(Boolean), [current])
  state.renewCaptcha()
  assert.equal(state.captchaId.value, current)
  assert.equal(await state.beginSubmission(form), '')
  state.submitting.value = false
  state.renewCaptcha()
  assert.notEqual(state.captchaId.value, current)
  assert.equal(state.captchaReady.value, false)
})

test('a refresh or failed image during validation invalidates the pending submit', async () => {
  const state = useCaptcha(url)
  state.onCaptchaLoad()
  const form = { validate: async () => true }
  const stale = state.beginSubmission(form)
  state.renewCaptcha()
  state.onCaptchaLoad()
  assert.equal(await stale, '')
  const pending = state.beginSubmission(form)
  state.onCaptchaError()
  assert.equal(await pending, '')
  assert.equal(state.submitting.value, false)
})

test('a missing secure random source never produces a URL or enables the form', () => {
  const state = useCaptcha(url, null)
  assert.equal(state.captchaId.value, '')
  assert.equal(state.captchaUrl.value, '')
  assert.equal(state.captchaLoading.value, false)
  assert.match(state.captchaError.value, /浏览器/)
  state.onCaptchaLoad()
  assert.equal(state.captchaReady.value, false)
})

test('a failed refresh cannot reuse the last ID and a later retry can recover', () => {
  let available = true
  const random = {
    getRandomValues(bytes) {
      if (!available) throw new Error('unavailable')
      return globalThis.crypto.getRandomValues(bytes)
    }
  }
  const state = useCaptcha(url, random)
  state.onCaptchaLoad()
  const original = state.captchaId.value
  available = false
  state.renewCaptcha()
  assert.equal(state.captchaId.value, '')
  assert.equal(state.captchaUrl.value, '')
  assert.equal(state.captchaReady.value, false)
  available = true
  state.renewCaptcha()
  assert.notEqual(original, state.captchaId.value)
  assert.equal(state.captchaReady.value, false)
  state.onCaptchaLoad()
  assert.equal(state.captchaReady.value, true)
})
