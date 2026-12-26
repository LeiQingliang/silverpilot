package com.cecsmsserve.service;

import com.cecsmsserve.entity.User;
import com.cecsmsserve.mapper.UserMapper;
import com.cecsmsserve.service.impl.UserServiceImpl;
import com.cecsmsserve.util.DemoAccessPolicy;
import com.cecsmsserve.util.JWTInterceptor;
import com.cecsmsserve.util.JWTUtil;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AccountLifecycleTests {
    private final UserMapper mapper = mock(UserMapper.class);
    private final JWTUtil jwt = new JWTUtil(UUID.randomUUID().toString(), Duration.ofMinutes(3));
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserServiceImpl service = new UserServiceImpl(mapper, jwt, encoder);

    private User account(String password) {
        User user = new User();
        user.setId(21);
        user.setRoleId(4);
        user.setUsername("x".repeat(32));
        user.setName("Synthetic");
        user.setPassword(password);
        user.setTelephone(String.join("", "139", "0000", "0000"));
        user.setIdNum(String.join("", "990000", "19900101", "001", "0"));
        return user;
    }

    @Test
    void registrationAndLoginAcceptMaxLengthButNeverTruncateUtf8() {
        when(mapper.insert(any(User.class))).thenAnswer(i -> {
            i.getArgument(0, User.class).setId(21);
            return 1;
        });
        for (String value : new String[] {"a".repeat(72), "汉".repeat(24), "🔑".repeat(8)}) {
            User user = account(value);
            when(mapper.selectOne(any())).thenReturn(null);
            assertEquals(200, service.register(user).getCode());
            assertTrue(encoder.matches(value, user.getPassword()));
            when(mapper.selectActiveByIdentifier(user.getUsername(), false)).thenReturn(user);
            assertEquals(200, service.login(user.getUsername(), value).getCode());
            assertNotNull(user.getToken());
            assertNull(user.getPassword());
        }
    }

    @Test
    void unknownAndUnusableAccountsStillRunPasswordCheckButNeverAuthenticate() {
        var checks = mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        when(checks.encode(any())).thenReturn("timing-shield");
        when(checks.matches(any(), any())).thenReturn(true);
        var loginService = new UserServiceImpl(mapper, jwt, checks);
        assertNotEquals(200, loginService.login("unknown", "valid-input").getCode());
        User locked = account(null);
        when(mapper.selectActiveByIdentifier(locked.getTelephone(), true)).thenReturn(locked);
        assertNotEquals(200, loginService.login(locked.getTelephone(), "valid-input").getCode());
        verify(checks, times(2)).matches("valid-input", "timing-shield");
    }

    @Test
    void invalidInputsNeverReachDatabaseOrEncoder() {
        for (String bad : new String[] {"abc", " ".repeat(10), "汉".repeat(25), "a".repeat(73)}) {
            assertNotEquals(200, service.register(account(bad)).getCode());
            assertNotEquals(200, service.insert(account(bad)).getCode());
            assertNotEquals(200, service.login("visitor", bad).getCode());
        }
        User user = account("safe-for-test");
        user.setUsername(user.getTelephone());
        assertNotEquals(200, service.register(user).getCode());
        user.setUsername("a".repeat(33));
        assertNotEquals(200, service.register(user).getCode());
        user.setUsername("visitor");
        user.setAddress("a".repeat(256));
        assertNotEquals(200, service.register(user).getCode());
        for (String invalid : new String[] {null, "", "   ", "abc", "x".repeat(33)}) {
            assertNotEquals(200, service.login(invalid, "valid-format").getCode());
        }
        assertNotEquals(200, service.login("visitor", null).getCode());
        verifyNoInteractions(mapper);
    }

    @Test
    void changedPasswordAndRoleInvalidatePriorSessionsAndDisabledUsersCannotLogin() throws Exception {
        User user = account(encoder.encode("123456"));
        String token = jwt.buildToken(user);
        var session = jwt.session(token);
        jwt.requireCurrent(session, user);
        user.setPassword(encoder.encode("changed-pass"));
        user.setSessionVersion(1);
        assertThrows(IllegalArgumentException.class, () -> jwt.requireCurrent(session, user));
        var accountService = mock(IUserService.class);
        when(accountService.findActiveSession(21)).thenReturn(user);
        var interceptor = new JWTInterceptor(accountService, jwt, new DemoAccessPolicy(false, "1,17"));
        var request = new MockHttpServletRequest("GET", "/user/selectById/21");
        request.addHeader("Authorization", "Bearer " + jwt.buildToken(user));
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
        when(accountService.findActiveSession(21)).thenReturn(null);
        var response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
        assertNotEquals(200, service.login(user.getUsername(), "changed-pass").getCode());
        when(mapper.selectActiveByIdentifier(user.getUsername(), false)).thenReturn(user);
        user.setRoleId(4);
        user.setPassword("plain-text-fixture");
        assertNotEquals(200, service.login(user.getUsername(), "plain-text-fixture").getCode());
        user.setPassword(encoder.encode("123456"));
        assertEquals(200, service.login(user.getUsername(), "123456").getCode());
    }

    @Test
    void profileHasOneRoleAndOnePhoneAndNeverReturnsAPassword() {
        JsonMapper json = JsonMapper.builder().build();
        User user = json.readValue("{\"id\":21,\"roleId\":0,\"role\":1,\"telephone\":\"test\",\"phone\":\"other\"}", User.class);
        assertEquals(0, user.getRoleId());
        assertEquals("test", user.getTelephone());
        user.setPassword("unpublished");
        var result = json.valueToTree(user);
        assertFalse(result.has("role") || result.has("phone") || result.has("password"));
    }
}
