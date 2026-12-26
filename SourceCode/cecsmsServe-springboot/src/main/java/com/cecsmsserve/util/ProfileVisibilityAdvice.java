package com.cecsmsserve.util;

import com.cecsmsserve.controller.AgentOperationsController;
import com.cecsmsserve.controller.AgentOperationsWorkflowController;
import com.cecsmsserve.controller.UserController;
import com.cecsmsserve.util.result.CommonResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Set;

/**
 * Project a copy at the HTTP boundary, including nested MyBatis associations
 * and paged records. Never blank the original entity or an ORM cache entry.
 */
@RestControllerAdvice(basePackages = "com.cecsmsserve.controller")
public class ProfileVisibilityAdvice implements ResponseBodyAdvice<Object> {
    private static final Set<Class<?>> OPERATIONS = Set.of(
            AgentOperationsController.class, AgentOperationsWorkflowController.class);
    private static final List<String> PRIVATE_FIELDS = List.of(
            "telephone", "phone", "idNum", "address", "birthday", "age", "sex", "department", "point",
            "userTelephone", "userAvatar", "serviceAddress", "orderDetail", "remark", "token", "password");
    private final JsonMapper json;

    public ProfileVisibilityAdvice(JsonMapper json) {
        this.json = json;
    }

    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
        return CommonResult.class.isAssignableFrom(method.getParameterType())
                || OPERATIONS.contains(method.getContainingClass());
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter method, MediaType media,
                                  Class<? extends HttpMessageConverter<?>> converter,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body == null || !(request instanceof ServletServerHttpRequest servlet)) return body;
        HttpServletRequest http = servlet.getServletRequest();
        // Successful login only needs a session and a minimal display identity.
        if (method.getContainingClass() == UserController.class && method.getMethod() != null
                && "login".equals(method.getMethod().getName()) && body instanceof CommonResult<?> result
                && result.getCode() == 200) {
            JsonNode copy = json.valueToTree(body);
            if (copy.get("result") instanceof ObjectNode user) {
                user.retain("id", "roleId", "username", "name", "token");
            }
            return copy;
        }
        if (!(http.getAttribute(JWTInterceptor.USER_ID_ATTRIBUTE) instanceof Integer viewer)) return body;
        boolean shared = JWTInterceptor.isDemo(http);
        if (!shared && !Integer.valueOf(4).equals(http.getAttribute(JWTInterceptor.USER_ROLE_ATTRIBUTE))) {
            return body;
        }
        JsonNode copy = json.valueToTree(body);
        project(copy, viewer, shared, OPERATIONS.contains(method.getContainingClass()));
        return copy;
    }

    private void project(JsonNode node, int viewer, boolean shared, boolean operations) {
        if (node instanceof ObjectNode row) {
            if (operations) {
                row.remove(List.of("userId", "ownerId", "runId", "evidenceRef", "changeRef"));
            }
            if (row.has("roleId") || row.has("username")) {
                int id = row.path("id").asInt(-1);
                if (shared) {
                    row.retain("id", "roleId");
                    row.put("name", "演示用户 #" + id);
                    row.put("username", "demo_" + id);
                    row.put("readOnlyDemo", true);
                } else if (id != viewer) {
                    row.retain("id", "name", "roleId", "department");
                }
            } else if (shared) {
                if (row.has("name") && (row.has("telephone") || row.has("singin") || row.has("orderState")
                        || row.has("myState"))) row.put("name", "演示用户");
                row.remove(PRIVATE_FIELDS);
                if (row.hasNonNull("userName")) row.put("userName", "社区用户");
                if (row.hasNonNull("replyToUserName")) row.put("replyToUserName", "社区用户");
                if (row.hasNonNull("createUserName")) row.put("createUserName", "社区工作人员");
                if (row.path("isDeleted").asInt(0) != 0 && row.has("content")) row.put("content", "已删除");
            } else if (row.has("userName") && row.has("content")) {
                row.remove(List.of("userTelephone", "userAvatar"));
                if (row.path("userId").asInt(-1) != viewer) row.put("userName", "社区用户");
                if (row.hasNonNull("replyToUserName")) row.put("replyToUserName", "社区用户");
            }
        }
        if (node.isObject() || node.isArray()) {
            for (JsonNode child : node.values()) project(child, viewer, shared, operations);
        }
    }
}
