import assert from 'node:assert/strict'
import test from 'node:test'
import { serviceTypeDraft, serviceTypeRequest } from '../src/utils/serviceType.js'

test('creating a child after closing an edit never updates the previous row', () => {
  const previous = serviceTypeDraft({ id: 7, serviceName: '服务', leaderId: 3, state: 0 })
  const child = serviceTypeDraft(null, 9)
  assert.equal(previous.id, 7)
  assert.equal(child.id, -1)
  assert.equal(child.serviceName, '')
  child.serviceName = '  接送  '
  assert.deepEqual(serviceTypeRequest(child), {
    creating: true, data: { leaderId: 9, serviceName: '接送', state: 1 }
  })
})

test('editing preserves the category fields without sending nested rows or booking data', () => {
  const draft = serviceTypeDraft({
    id: 8, serviceName: '上门', state: 0, image: '/image/demo.webp',
    children: [{ id: 3 }], hasChildren: true, uId: 42
  })
  const result = serviceTypeRequest(draft)
  assert.equal(result.creating, false)
  assert.deepEqual(result.data, { id: 8, serviceName: '上门', state: 0, image: '/image/demo.webp' })
  const parent = serviceTypeDraft()
  parent.serviceName = '社区'
  assert.deepEqual(serviceTypeRequest(parent).data, { serviceName: '社区', state: 1 })
})

test('invalid categories never select a write operation', () => {
  assert.throws(() => serviceTypeRequest({ id: -1, serviceName: '  ' }), /名称/)
  assert.throws(() => serviceTypeRequest({ id: -1, serviceName: 'a'.repeat(101) }), /名称/)
  assert.throws(() => serviceTypeRequest({ serviceName: '社区' }), /编辑/)
})
