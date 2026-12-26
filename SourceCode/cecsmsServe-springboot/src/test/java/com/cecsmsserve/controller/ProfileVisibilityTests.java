package com.cecsmsserve.controller;

import com.cecsmsserve.entity.Report;
import com.cecsmsserve.entity.ServiceOrder;
import com.cecsmsserve.entity.User;
import com.cecsmsserve.service.DeepSeekClient;
import com.cecsmsserve.service.IReportService;
import com.cecsmsserve.service.IUserService;
import com.cecsmsserve.util.*;
import com.cecsmsserve.util.result.CommonResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProfileVisibilityTests {
    private final IUserService users = mock(IUserService.class);
    private final IReportService reports = mock(IReportService.class);
    private final DeepSeekClient deepSeek = mock(DeepSeekClient.class);
    private final User privateUser = user(21, 4);
    private MockMvc mvc;

    private static User user(int id, int role) {
        User user = new User();
        user.setId(id);
        user.setRoleId(role);
        user.setUsername("private-login");
        user.setName("private-name");
        user.setTelephone("private-phone");
        user.setIdNum("private-id");
        user.setAddress("private-home");
        return user;
    }

    @BeforeEach
    void setup() {
        JWTUtil jwt = mock(JWTUtil.class);
        for (User account : List.of(user(1, 1), user(17, 4), user(19, 1), privateUser)) {
            when(jwt.session("session-" + account.getId())).thenReturn(new JWTUtil.Session(account.getId(), 0));
            when(users.getById(account.getId())).thenReturn(account);
            when(users.findActiveSession(account.getId())).thenReturn(account);
        }
        when(users.selectById(21)).thenReturn(new CommonResult<>(privateUser));
        var userController = new UserController(users, mock(AuthenticationRateLimiter.class), mock(CaptchaService.class));
        var reportController = new ReportController(reports, users, deepSeek, "mock", false);
        mvc = MockMvcBuilders.standaloneSetup(userController, reportController)
                .setControllerAdvice(new ProfileVisibilityAdvice(JsonMapper.builder().build()))
                .addInterceptors(new JWTInterceptor(users, jwt, new DemoAccessPolicy(true, "1,17"))).build();
    }

    @Test
    void demoMasksPagedRecordsAndPrivateProfilesWithoutMutatingTheSource() throws Exception {
        ServiceOrder order = new ServiceOrder();
        order.setUser(privateUser);
        order.setManager(user(9, 2));
        order.setServiceAddress("private-service-address");
        order.setOrderDetail("private-notes");
        order.setTelephone("private-phone");
        order.setName("private-order-name");
        when(users.selectByRidByPage(4, 1, 10)).thenReturn(new CommonResult<>(Map.of(
                "records", List.of(privateUser, order, Map.of("userName", "private-name",
                        "remark", "private-remark", "replies", List.of(Map.of("userTelephone", "private-phone")))))));
        var response = mvc.perform(get("/user/selectByRidByPage/4/1/10").header("Authorization", "Bearer session-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.records[0].username").value("demo_21"))
                .andExpect(jsonPath("$.result.records[1].user.id").value(21)).andReturn().getResponse();
        org.junit.jupiter.api.Assertions.assertFalse(response.getContentAsString().contains("private-"));
        assertEquals("private-home", privateUser.getAddress());
        for (int viewer : new int[]{19, 21}) {
            mvc.perform(get("/user/selectById/21").header("Authorization", "Bearer session-" + viewer))
                    .andExpect(jsonPath("$.result.telephone").value("private-phone"));
        }
        mvc.perform(get("/user/selectById/21").header("Authorization", "Bearer session-17"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void onlySharedSessionsReceiveTheReadOnlyProfileMarker() throws Exception {
        when(users.selectById(17)).thenReturn(new CommonResult<>(user(17, 4)));
        mvc.perform(get("/user/selectById/17").header("Authorization", "Bearer session-17"))
                .andExpect(jsonPath("$.result.readOnlyDemo").value(true))
                .andExpect(jsonPath("$.result.telephone").doesNotExist())
                .andExpect(jsonPath("$.result.idNum").doesNotExist());
        mvc.perform(get("/user/selectById/21").header("Authorization", "Bearer session-21"))
                .andExpect(jsonPath("$.result.readOnlyDemo").doesNotExist())
                .andExpect(jsonPath("$.result.telephone").value("private-phone"));
    }

    @Test
    void sharedAccountCannotSearchProfilesOrAnalyzeSomeoneElsesReport() throws Exception {
        Report report = new Report();
        report.setuId(21);
        when(reports.getById(6)).thenReturn(report);
        for (String path : List.of("/user/selectByNameOrIdNum/sample", "/user/selectByUsername/sample",
                "/report/selectByuId/21", "/report/analyze/6")) {
            mvc.perform(get(path).header("Authorization", "Bearer session-1"))
                    .andExpect(jsonPath("$.code").value(403));
        }
        verifyNoInteractions(deepSeek);
        verify(reports, never()).selectByuId(21);
        when(reports.selectByuId(21)).thenReturn(new CommonResult<>(List.of()));
        mvc.perform(get("/report/selectByuId/21").header("Authorization", "Bearer session-19"))
                .andExpect(jsonPath("$.code").value(200));
        verify(reports).selectByuId(21);
    }
}
