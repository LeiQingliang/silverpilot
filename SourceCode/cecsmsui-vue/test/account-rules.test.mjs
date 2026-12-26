import assert from 'node:assert/strict'
import test from 'node:test'
import { passwordError, usernameError, loginPasswordRules, newPasswordRules } from '../src/utils/accountRules.js'

test('new and legacy credentials agree across the sign-in and account forms', () => {
  for (const name of ['admin', 'linge', 'a_123', 'x'.repeat(32)]) {
    assert.equal(usernameError(name), '')
    assert.equal(usernameError(name, true), '')
  }
  for (const name of ['aaaa', 'x'.repeat(33), 'name!']) assert.ok(usernameError(name))
  const phone = ['139', '0000', '0000'].join('')
  assert.ok(usernameError(phone))
  assert.equal(usernameError(phone, true), '')
  assert.equal(passwordError('123456', true), '')
  assert.ok(passwordError('123456'))
  for (const [rules, accepted] of [[loginPasswordRules, true], [newPasswordRules, false]]) {
    rules[0].validator({}, '123456', error => assert.equal(!error, accepted))
  }
})

test('BCrypt limits apply to UTF-8 bytes without truncating the password', () => {
  for (const value of ['x'.repeat(72), '汉'.repeat(24), '🔑'.repeat(8), 'abc DEF!']) {
    assert.equal(passwordError(value), '')
    assert.equal(passwordError(value, true), '')
  }
  for (const value of ['x'.repeat(73), '汉'.repeat(25), ' '.repeat(9)]) {
    assert.ok(passwordError(value))
    assert.ok(passwordError(value, true))
  }
  assert.ok(passwordError('🔑'.repeat(7)))
})
