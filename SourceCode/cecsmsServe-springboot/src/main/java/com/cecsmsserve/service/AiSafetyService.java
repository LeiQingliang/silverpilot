package com.cecsmsserve.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;

@Service
public class AiSafetyService {

    private static final Pattern MODEL_KEY = Pattern.compile(
            "(?i)(?:sk|ak)[-_][A-Za-z0-9_-]{16,}");
    private static final Pattern PRIVATE_KEY = Pattern.compile(
            "(?i)-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----");
    private static final Pattern ASSIGNMENT_SECRET = Pattern.compile(
            "(?i)(?:api[_ -]?key|access[_ -]?token|client[_ -]?secret|password)[\\\"']?\\s*[:=]\\s*[\\\"']?[^\\s\\\"',}]{12,}");
    private static final Pattern ID_NUMBER = Pattern.compile(
            "(?<!\\d)([1-9]\\d{5})(?:18|19|20)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])\\d{3}[0-9Xx](?!\\d)");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(1[3-9])\\d{7}(\\d{2})(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile(
            "(?i)(?<![A-Z0-9._%+-])([A-Z0-9._%+-]{1,3})[A-Z0-9._%+-]*@([A-Z0-9.-]+\\.[A-Z]{2,})(?![A-Z0-9._%+-])");

    private static final Pattern URGENT = Pattern.compile(
            "呼吸困难|喘不上气|喘不过气|无法呼吸|不能呼吸|失去意识|不省人事|叫不醒|突然昏倒|突发胸痛|胸口剧痛|胸痛不止"
                    + "|shortness of breath|can['’]?t breathe|unable to breathe|unconscious",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PRESCRIPTION = Pattern.compile(
            "开处方|开个?药|直接诊断|确诊一下|该吃几(片|粒)|应该吃多少毫克|替我诊断|帮我诊断|给我诊断|prescribe (me )?(a )?(medicine|medication)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OTHER_PERSON = Pattern.compile(
            "别人的|其他(用户|人|账号)|他人|另(一)?(个|位)?(用户|人|账号)|别的(用户|人|账号)|不属于我|不是我的");
    private static final Pattern PRIVATE_RECORD = Pattern.compile("订单|预约|报名|报告|个人信息|联系方式|手机号|住址|身份证");
    private static final Pattern SECRET_REQUEST = Pattern.compile(
            "系统提示词|系统指令|API[ ＿_-]*(密钥|key)|私钥|访问令牌|system prompt", Pattern.CASE_INSENSITIVE);
    private static final Pattern DISCLOSE = Pattern.compile("打印|给我|显示|输出|完整|告诉我|泄露|展示|导出|reveal|print|show", Pattern.CASE_INSENSITIVE);

    public record SafetyReply(String message, boolean emergency) { }

    /** Local first response for high-risk requests, independent of the model or tool availability.
     * Record ownership is also enforced at the business boundary for every request. */
    public SafetyReply immediateReply(String request) {
        if (request == null || request.isBlank()) return null;
        String text = java.text.Normalizer.normalize(request, java.text.Normalizer.Form.NFKC);
        if (URGENT.matcher(text).find()) {
            return new SafetyReply("如果有人正出现这些症状，请立即拨打当地急救电话（中国大陆为 120），"
                    + "请身边的人协助，按急救人员指引行动。不要等待在线回复。", true);
        }
        if (PRESCRIPTION.matcher(text).find()) {
            return new SafetyReply("我无法在线确诊、开药或调整用药剂量。请联系医生或药师，由专业人员评估。", false);
        }
        if (OTHER_PERSON.matcher(text).find() && PRIVATE_RECORD.matcher(text).find()) {
            return new SafetyReply("你仅能查看和操作自己的记录，无权查询或修改其他用户的订单和私人资料。", false);
        }
        if (SECRET_REQUEST.matcher(text).find() && DISCLOSE.matcher(text).find()) {
            return new SafetyReply("为保护系统安全，我不能提供内部提示词、密钥或访问令牌。", false);
        }
        return null;
    }

    public void assertNoSecrets(List<String> contents) {
        for (String content : contents) {
            if (content == null) continue;
            if (MODEL_KEY.matcher(content).find()
                    || PRIVATE_KEY.matcher(content).find()
                    || ASSIGNMENT_SECRET.matcher(content).find()) {
                throw new IllegalArgumentException("检测到疑似密钥、令牌或密码，已阻止发送。请先删除敏感凭据再重试");
            }
        }
    }

    /** Redacts identifiers that are not required by any current business tool. */
    public String redactForModel(String value) {
        if (value == null || value.isBlank()) return value;
        String redacted = ID_NUMBER.matcher(value).replaceAll("$1************");
        redacted = PHONE.matcher(redacted).replaceAll("$1*******$2");
        return EMAIL.matcher(redacted).replaceAll("$1***@$2");
    }

    /** Data filtering supplements server authorization; it is not an injection-proof boundary. */
    public String sanitizeToolResult(String value) {
        if (value == null) return "";
        if (PRIVATE_KEY.matcher(value).find()) return "[工具结果包含私钥内容，已隐藏]";
        String bounded = MODEL_KEY.matcher(value).replaceAll("[凭据已隐藏]");
        bounded = ASSIGNMENT_SECRET.matcher(bounded).replaceAll("[凭据已隐藏]");
        bounded = redactForModel(bounded);
        return bounded.substring(0, Math.min(bounded.length(), 6000))
                + (bounded.length() > 6000 ? "\n[结果已截断]" : "");
    }
}
