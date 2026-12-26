// Shared by registration, sign-in and staff account creation. BCrypt limits bytes.
const utf8 = new TextEncoder()

export function usernameError(value, login = false) {
  const username = String(value ?? '').trim()
  if (!/^[A-Za-z0-9_]{5,32}$/.test(username)) return '请输入5-32位字母、数字或下划线'
  if (!login && /^1[2-9][0-9]{9}$/.test(username)) return '用户名不能与手机号格式相同'
  return ''
}

export function passwordError(value, login = false) {
  const minimum = login ? 6 : 8
  if (typeof value !== 'string' || !value.trim() || Array.from(value).length < minimum) {
    return '密码至少需要' + minimum + '个字符，不能全为空格'
  }
  if (utf8.encode(value).length > 72) return '密码最多72个字节，一个汉字通常占3个字节'
  return ''
}

function rules(validate, login) {
  return [{
    required: true,
    trigger: 'blur',
    validator(_rule, value, done) {
      const message = validate(value, login)
      done(message ? new Error(message) : undefined)
    }
  }]
}

export const newUsernameRules = rules(usernameError, false)
export const newPasswordRules = rules(passwordError, false)
export const loginNameRules = rules(usernameError, true)
export const loginPasswordRules = rules(passwordError, true)
