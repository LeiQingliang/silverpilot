import assert from 'node:assert/strict'
import test from 'node:test'
import vm from 'node:vm'
import { createPinia, defineStore } from 'pinia'
import { readFile } from 'node:fs/promises'
import { activityAvailability, canCancelRegistration } from '../src/utils/activity-date.js'

const source = await readFile(
  new URL('../src/components/front/myActivity/MyActivityView.vue', import.meta.url),
  'utf8'
)

test('activity cancellation popconfirm always receives a concrete reference child', () => {
  assert.equal((source.match(/<el-popconfirm\s+v-if="canCancelRegistration\(scope\.row, now\)"/g) || []).length, 2)
  assert.doesNotMatch(
    source,
    /<template #reference>\s*<el-button[^>]*\bv-if=/,
    'a conditional reference child makes Element Plus render ElOnlyChild warnings'
  )
})

test('both desktop cancellation actions pass the row instead of the table index', () => {
  const rowConfirmHandlers = source.match(/@confirm="toCancel\(scope\.row\)"/g) || []
  assert.equal(rowConfirmHandlers.length, 2)
  assert.doesNotMatch(source, /toCancel\(scope\.\$index/)
})

const sample = { activityDate: '2027-01-01', startTime: '00:15:00', endTime: '01:00:00',
  state: 1, signNum: 1, limitNum: 2, myState: '报名成功', aState: '未开始' }
const start = Date.parse('2026-12-31T16:15:00Z')

test('registration closes at the Beijing start instant even if the server is due to refresh state', () => {
  assert.equal(activityAvailability(sample, start - 1), '开放报名')
  assert.equal(activityAvailability(sample, start), '报名截止')
  assert.equal(activityAvailability(sample, Date.parse('2026-12-31T17:00:00Z')), '活动已结束')
  assert.equal(activityAvailability({ ...sample, state: 0 }, start - 1), '活动已取消')
  assert.equal(activityAvailability({ ...sample, state: 2 }, start - 1), '报名截止')
  assert.equal(activityAvailability({ ...sample, state: 3 }, start - 1), '活动已结束')
  assert.equal(activityAvailability({ ...sample, signNum: 2 }, start - 1), '名额已满')
  assert.equal(activityAvailability({ ...sample, limitNum: 0 }, start - 1), '开放报名')
})

test('incomplete or invalid activity times never offer registration', () => {
  for (const change of [{ startTime: null }, { endTime: '00:10:00' }, { startTime: '24:00' },
    { activityDate: '2027-02-29' }, { activityDate: '2027-02-31' }, { startTime: '00:60' }]) {
    assert.equal(activityAvailability({ ...sample, ...change }, start - 1), '时间待确认')
  }
})

test('only a confirmed upcoming registration can be cancelled', () => {
  assert.equal(canCancelRegistration(sample, start - 1), true)
  assert.equal(canCancelRegistration({ ...sample, startTime: '00:15' }, start - 1), true)
  assert.equal(canCancelRegistration(sample, start), false)
  assert.equal(canCancelRegistration({ ...sample, startTime: null }, start - 1), false)
  for (const aState of ['报名截止', '已取消', '已结束', '进行中']) {
    assert.equal(canCancelRegistration({ ...sample, aState }, start - 1), false)
  }
  for (const myState of ['已取消报名', '报名审核中']) {
    assert.equal(canCancelRegistration({ ...sample, myState }, start - 1), false)
  }
})

test('a pending cancellation cannot be submitted twice and a refresh failure preserves success', async () => {
  const script = await readFile(new URL('../src/stores/myactivity.js', import.meta.url), 'utf8')
  const module = script.replace(/^import .+$/gm, '').replace('export const useMyactivityStore =', 'const useMyactivityStore =')
  const calls = [], notices = []
  let finish
  const result = new Promise(resolve => { finish = resolve })
  const useStore = vm.runInNewContext(module + '\nuseMyactivityStore', {
    defineStore,
    sessionStorage: { getItem: () => JSON.stringify({ id: 17 }) },
    $axios: {
      post: async (path, payload) => { calls.push([path, { ...payload }]); return result },
      get: async () => { throw new Error('refresh interrupted') }
    },
    ElMessage: Object.fromEntries(['success', 'warning', 'error'].map(type => [type, () => notices.push(type)]))
  })
  const store = useStore(createPinia())
  const row = { ...sample, id: 8 }
  const first = store.update(row)
  await store.update(row)
  assert.deepEqual(calls, [['/userActivity/update', { id: 8, state: '已取消报名' }]])
  finish({ data: { code: 200 } })
  await first
  assert.equal(row.myState, '已取消报名')
  assert.equal(store.cancelling[8], undefined)
  assert.deepEqual(notices, ['success', 'warning'])
})
