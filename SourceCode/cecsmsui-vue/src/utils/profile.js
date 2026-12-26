// Both endpoints accept partial updates. Keep unrelated and privileged fields
// out of ordinary edits, including old synthetic identifiers that were not edited.
const personal = ['name', 'sex', 'birthday', 'idNum', 'telephone', 'address']
const staff = ['username', 'name', 'sex', 'telephone']

export function profileChanges(original, draft, management = false) {
  const fields = management ? staff : personal
  const payload = { id: original.id }
  for (const field of fields) {
    const value = draft[field]
    if (value === original[field] || value == null) continue
    const trimmed = typeof value === 'string' ? value.trim() : value
    if (trimmed !== original[field]) payload[field] = trimmed
  }
  if (management && original.roleId === 4 && !original.birthday) {
    if (draft.age !== undefined && draft.age !== original.age) payload.age = draft.age
  }
  if (management && original.roleId === 4 && draft.address != null && draft.address !== original.address) {
    payload.address = draft.address.trim()
  }
  return payload
}

// Editing an unrelated field must never force somebody to enter real contact
// details just to replace an old placeholder. New data still uses the strict rule.
export function phoneRules(original = () => undefined) {
  return [{
    trigger: 'blur',
    validator(_rule, value, done) {
      if (original() && value === original()) return done()
      if (/^1[3-9]\d{9}$/.test(String(value ?? '').trim())) return done()
      done(new Error('请填写正确的 11 位手机号'))
    }
  }]
}

export function identityError(value, previous) {
  if (previous && value === previous) return ''
  const id = String(value ?? '').trim()
  if (!id && !previous) return ''
  return /^[1-9]\d{5}(?:18|19|20)\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\d|3[01])\d{3}[0-9Xx]$/.test(id)
    ? '' : '请填写正确的 18 位身份证号'
}
