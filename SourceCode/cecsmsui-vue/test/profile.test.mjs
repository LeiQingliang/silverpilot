import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import vm from 'node:vm'
import { createPinia, defineStore } from 'pinia'
import { identityError, phoneRules, profileChanges } from '../src/utils/profile.js'

const original = Object.freeze({
  id: 12, roleId: 4, username: 'example', name: 'Fixture', age: 34, birthday: '1992-02-03',
  idNum: 'SYNTHETIC-ID-DEMO', telephone: 'demo-phone', address: 'Example'
})

test('an ordinary profile update sends only edited fields with its original ID', () => {
  const draft = { ...original, id: 55, roleId: 1, name: ' New name ', username: 'other',
    token: 'unrelated', password: 'unrelated', age: 1, point: 99, department: 'other' }
  assert.deepEqual(profileChanges(original, draft), { id: 12, name: 'New name' })
  assert.deepEqual(profileChanges(original, original), { id: 12 })
  assert.deepEqual(profileChanges(original, { ...original, address: ' New ' }), { id: 12, address: 'New' })
})

test('staff editors never submit an unrelated identity, role or computed age', () => {
  const draft = { ...original, roleId: 2, idNum: 'other', age: 71, address: 'New address',
    sex: '女', department: 'other', username: 'updated' }
  assert.deepEqual(profileChanges(original, draft, true),
    { id: 12, address: 'New address', sex: '女', username: 'updated' })
  assert.deepEqual(profileChanges({ ...original, roleId: 3 }, draft, true),
    { id: 12, sex: '女', username: 'updated' })
  assert.equal(profileChanges({ ...original, birthday: null }, draft, true).age, 71)
})

test('only unchanged synthetic values pass without valid replacement data', () => {
  const validate = (value, baseline) => {
    let result
    phoneRules(() => baseline)[0].validator(null, value, e => { result = e ? e.message : '' })
    return result
  }
  assert.equal(validate(original.telephone, original.telephone), '')
  assert.ok(validate('different', original.telephone))
  assert.ok(validate(original.telephone))
  assert.ok(validate(''))
  assert.equal(validate(['139', '0000', '0000'].join('')), '')
  assert.equal(identityError(original.idNum, original.idNum), '')
  assert.equal(identityError(undefined, undefined), '')
  assert.ok(identityError('x', original.idNum))
  assert.ok(identityError('', original.idNum))
  assert.ok(identityError('0'.repeat(15), original.idNum))
  assert.equal(identityError(['123456', '20001123', '111X'].join(''), original.idNum), '')
})

const script = (await readFile(new URL('../src/stores/user.js', import.meta.url), 'utf8'))
  .replace(/^import .+$/gm, '').replace('export const useUserStore =', 'const useUserStore =')
function editor(post) {
  const useStore = vm.runInNewContext(script + '\nuseUserStore', {
    defineStore, profileChanges, ElNotification() {},
    $axios: { post, get: async () => ({ data: { code: 200, result: [] } }) }
  })
  return useStore(createPinia())
}

test('opening an existing user prevents an implicit role change and duplicate saves', async () => {
  let finish
  const pending = new Promise(resolve => { finish = resolve })
  const requests = []
  const store = editor((path, body) => { requests.push([path, body]); return pending })
  store.pre4Edit(original)
  store.formData.name = 'Edited'
  const save = store.submitUser(3)
  await store.submitUser(3)
  assert.equal(store.saving, true)
  assert.deepEqual(requests, [['/user/update', { id: 12, name: 'Edited' }]])
  finish({ data: { code: 200 } })
  await save
  assert.equal(store.saving, false)
  assert.equal(store.dialogVisible, false)
  store.pre4Add()
  assert.equal(store.original.telephone, undefined)
  assert.equal(store.formData.id, undefined)
})

test('read-only profiles do not issue writes and a connection failure retains the draft', async () => {
  let count = 0
  const store = editor(async () => { count++; throw new Error('interrupted') })
  store.pre4Edit({ ...original, readOnlyDemo: true })
  store.formData.name = 'Other'
  await store.submitUser(4)
  assert.equal(count, 0)
  store.pre4Edit(original)
  store.formData.name = 'Changed'
  await store.submitUser(4)
  assert.equal(count, 1)
  assert.equal(store.saving, false)
  assert.equal(store.dialogVisible, true)
  assert.equal(store.formData.name, 'Changed')
})
