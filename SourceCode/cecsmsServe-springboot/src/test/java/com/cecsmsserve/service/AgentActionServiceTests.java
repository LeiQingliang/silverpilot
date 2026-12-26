package com.cecsmsserve.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cecsmsserve.entity.AgentAction;
import com.cecsmsserve.mapper.AgentActionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:actiontest;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=12000;NON_KEYWORDS=USER")
@ActiveProfiles("test")
class AgentActionServiceTests {

    // CI provisions an isolated, loopback-only MySQL schema with a restricted test user.
    @DynamicPropertySource
    static void disposableDatabase(DynamicPropertyRegistry registry) {
        String password = System.getenv("CECSMS_TEST_ACTION_MYSQL_PASSWORD");
        if (password == null || password.isBlank()) return;
        registry.add("spring.datasource.url", () ->
                "jdbc:mysql://127.0.0.1:3307/silverpilot_ci_actions?sslMode=DISABLED&allowPublicKeyRetrieval=true&serverTimezone=UTC");
        registry.add("spring.datasource.username", () -> "action_ci");
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private IUserService users;
    @Autowired
    private com.cecsmsserve.util.JWTUtil jwt;
    @Autowired
    private AgentActionService transactionalService;
    @MockitoBean
    private ToolExecutor concurrentExecutor;

    @Autowired
    private AgentActionMapper mapper;

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeEach
    void clearActions() {
        String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
        assertTrue("actiontest".equalsIgnoreCase(database) || "silverpilot_ci_actions".equals(database));
        jdbc.execute("CREATE TABLE IF NOT EXISTS `user` (id INT PRIMARY KEY, "
                + "roleId INT DEFAULT 4, username VARCHAR(255), name VARCHAR(255), password VARCHAR(255), "
                + "telephone VARCHAR(255), idNum VARCHAR(255), birthday DATE, age INT, sex VARCHAR(10), "
                + "address VARCHAR(255), department VARCHAR(255), point INT)");
        jdbc.update("INSERT IGNORE INTO `user` (id) VALUES (17), (18)");
        mapper.delete(new LambdaQueryWrapper<AgentAction>().in(AgentAction::getUserId, 17, 18, -1));
    }

    @Test
    void serviceAndMealBookingsAreOnlyProposalsUntilConfirmedAndCancellationScrubsArguments() {
        var types = mock(IServiceTypeService.class);
        var recipes = mock(IRecipeService.class);
        var serviceOrders = mock(IServiceOrderService.class);
        var recipeOrders = mock(IRecipeOrderService.class);
        var parent = new com.cecsmsserve.entity.ServiceType();
        parent.setId(7);
        parent.setState(1);
        var child = new com.cecsmsserve.entity.ServiceType();
        child.setId(11);
        child.setLeaderId(7);
        child.setState(1);
        child.setServiceName("助洁");
        var recipe = new com.cecsmsserve.entity.Recipe();
        recipe.setId(3);
        recipe.setName("测试餐");
        recipe.setStatus(1);
        when(types.getById(7)).thenReturn(parent);
        when(types.getById(11)).thenReturn(child);
        when(recipes.getById(3)).thenReturn(recipe);
        var validator = new ToolExecutor(mock(IActivityService.class), mock(IUserActivityService.class), types,
                serviceOrders, mock(IReportService.class), recipes, recipeOrders);
        var day = java.time.LocalDate.now().plusDays(1).toString();
        var service = validator.prepare("book_service", Map.of(
                "typeSId", 11, "reserveDate", day, "serviceAddress", "虚构测试地点"), 17);
        var meal = validator.prepare("book_recipe", Map.of(
                "recipeId", 3, "orderTime", day + " 12:00:00", "peopleCount", 2, "remark", "测试"), 17);
        for (var plan : List.of(service, meal)) {
            assertTrue(plan.requiresConfirmation());
            var pending = transactionalService.createPending(17, plan);
            assertEquals("PENDING", pending.status());
            assertEquals(plan.name(), pending.toolName());
            var cancelled = transactionalService.cancel(17, pending.confirmationToken());
            assertTrue(cancelled.success());
            assertEquals(AgentActionService.CANCELLED, cancelled.action().status());
            assertNull(mapper.selectById(pending.id()).getArgumentsJson());
            assertFalse(transactionalService.confirm(17, pending.confirmationToken()).success());
        }
        org.mockito.Mockito.verifyNoInteractions(serviceOrders, recipeOrders);
        org.mockito.Mockito.verify(concurrentExecutor, org.mockito.Mockito.never())
                .execute(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void confirmedActionExecutesOnlyOnceAndClearsArguments() {
        ToolExecutor executor = mock(ToolExecutor.class);
        AgentActionService service = new AgentActionService(
                mapper, executor, jsonMapper, Duration.ofMinutes(10), 20);
        ToolExecutor.ToolPlan plan = new ToolExecutor.ToolPlan(
                "cancel_service_order", Map.of("orderId", 7), "取消服务订单 #7", true);
        when(executor.prepare(eq("cancel_service_order"), anyMap(), eq(17))).thenReturn(plan);
        when(executor.execute(plan, 17)).thenReturn(new ToolExecutor.ToolResult(true, "订单已取消"));

        AgentActionService.ActionView pending = service.createPending(17, plan);
        AgentActionService.ActionExecution first = service.confirm(17, pending.confirmationToken());
        AgentActionService.ActionExecution second = service.confirm(17, pending.confirmationToken());

        assertTrue(first.success());
        assertTrue(second.success());
        assertEquals(AgentActionService.SUCCEEDED, second.action().status());
        verify(executor, times(1)).execute(plan, 17);
        AgentAction stored = mapper.selectById(pending.id());
        assertNull(stored.getArgumentsJson());
        assertNull(second.action().confirmationToken());
    }

    @Test
    void stateChangeDuringConfirmationBecomesTerminalFailure() {
        ToolExecutor executor = mock(ToolExecutor.class);
        AgentActionService service = new AgentActionService(
                mapper, executor, jsonMapper, Duration.ofMinutes(10), 20);
        ToolExecutor.ToolPlan plan = new ToolExecutor.ToolPlan(
                "cancel_service_order", Map.of("orderId", 8), "取消服务订单 #8", true);
        when(executor.prepare(eq("cancel_service_order"), anyMap(), eq(17)))
                .thenThrow(new IllegalArgumentException("订单状态已变更"));

        AgentActionService.ActionView pending = service.createPending(17, plan);
        AgentActionService.ActionExecution result = service.confirm(17, pending.confirmationToken());

        assertFalse(result.success());
        assertEquals(AgentActionService.FAILED, result.action().status());
        assertNull(mapper.selectById(pending.id()).getArgumentsJson());
    }

    @Test
    void workBuddyCallsAreVisibleWithoutPersistingCredentialsOrArguments() {
        AgentActionService service = new AgentActionService(
                mapper, mock(ToolExecutor.class), jsonMapper, Duration.ofMinutes(10), 20);

        service.recordIntegration("cecsms_list_services", true, "3 services returned");

        var history = service.integrationHistory(10);
        assertEquals(1, history.size());
        assertEquals(-1, history.getFirst().userId());
        assertEquals("mcp:cecsms_list_services", history.getFirst().toolName());
        assertEquals(AgentActionService.SUCCEEDED, history.getFirst().status());
        AgentAction stored = mapper.selectById(history.getFirst().id());
        assertNull(stored.getArgumentsJson());
        assertNull(stored.getConfirmationToken());
    }

    @Test
    void concurrentCreationAndConfirmationAreIdempotentAndOwnerScoped() throws Exception {
        var plan = new ToolExecutor.ToolPlan("cancel_service_order", Map.of("orderId", 42), "取消测试订单", true);
        when(concurrentExecutor.prepare(eq(plan.name()), anyMap(), eq(17))).thenReturn(plan);
        when(concurrentExecutor.execute(plan, 17)).thenReturn(new ToolExecutor.ToolResult(true, "已完成"));
        var created = together(() -> transactionalService.createPending(17, plan));
        assertEquals(1, created.stream().map(AgentActionService.ActionView::id).distinct().count());
        assertEquals(1, created.stream().map(AgentActionService.ActionView::confirmationToken).distinct().count());
        String token = created.getFirst().confirmationToken();
        assertFalse(transactionalService.createPending(18, plan).confirmationToken().equals(token));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> transactionalService.confirm(18, token));
        var confirmed = together(() -> transactionalService.confirm(17, token));
        assertTrue(confirmed.stream().allMatch(r -> r.success() && AgentActionService.SUCCEEDED.equals(r.action().status())));
        verify(concurrentExecutor, times(1)).execute(plan, 17);
        assertFalse(transactionalService.cancel(17, token).success());
        assertNull(mapper.selectById(created.getFirst().id()).getArgumentsJson());
    }

    @Test
    void expiredActionsCannotBeRevivedAndHistoryHidesSharedQueries() {
        var plan = new ToolExecutor.ToolPlan("cancel_service_order", Map.of("orderId", 7), "私人备注", true);
        var created = transactionalService.createPending(17, plan);
        jdbc.update("UPDATE agent_action SET expires_at = ? WHERE id = ?",
                java.time.LocalDateTime.now().minusDays(1), created.id());
        var expired = transactionalService.cancel(17, created.confirmationToken());
        assertFalse(expired.success());
        assertEquals(AgentActionService.EXPIRED, expired.action().status());
        assertNull(mapper.selectById(created.id()).getArgumentsJson());
        transactionalService.recordImmediate(17,
                new ToolExecutor.ToolPlan("search_knowledge_base", Map.of(), "私人查询", false),
                new ToolExecutor.ToolResult(true, "私人结果"));
        when(concurrentExecutor.isReadOnly(17)).thenReturn(true);
        for (var action : transactionalService.readOnlyHistory(17, 20)) {
            assertNull(action.confirmationToken());
            assertNull(action.resultMessage());
            assertEquals("演示查询", action.summary());
        }
        var saved = mapper.selectOne(new LambdaQueryWrapper<AgentAction>()
                .eq(AgentAction::getToolName, "search_knowledge_base"));
        assertFalse(saved.getSummary().contains("私人"));
        assertFalse(saved.getResultMessage().contains("私人"));
    }

    @Test
    void accountStateRevokesSessionsWithoutBreakingTheBusinessRole() {
        String phone = String.join("", "138", "0000", "0001");
        jdbc.update("INSERT INTO `user` (id, username, name, telephone) VALUES (21, 'test_login', 'Fixture', ?)", phone);
        try {
            var change = new com.cecsmsserve.entity.User();
            change.setId(21);
            change.setPassword("long-test-password-for-an-isolated-user-only");
            assertEquals(200, users.update(change).getCode());
            var login = users.login("test_login", change.getPassword());
            assertFalse(login.getCode() == 200);
            assertFalse(users.login(phone, "invalid-attempt").getCode() == 200);
            assertEquals(200, users.login(phone, "long-test-password-for-an-isolated-user-only").getCode());
            var session = users.login("test_login", "long-test-password-for-an-isolated-user-only");
            assertEquals(200, session.getCode());
            var issued = jwt.session(((com.cecsmsserve.entity.User) session.getResult()).getToken());
            assertEquals(1L, issued.version());
            jwt.requireCurrent(issued, users.findActiveSession(21));
            change.setPassword("another-isolated-test-password");
            assertEquals(200, users.update(change).getCode());
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> jwt.requireCurrent(issued, users.findActiveSession(21)));
            change.setRoleId(0);
            assertEquals(200, users.update(change).getCode());
            assertEquals(4, users.getById(21).getRoleId());
            assertNull(users.findActiveSession(21));
            assertFalse(users.login("test_login", "another-isolated-test-password").getCode() == 200);
            assertFalse(users.login(phone, "another-isolated-test-password").getCode() == 200);
            assertTrue(((List<?>) users.selectByNameOrIdNum("Fixture").getResult()).isEmpty());
            assertEquals(2, users.getUsersSum().getResult());
        } finally {
            jdbc.update("DELETE FROM account_state WHERE user_id=21");
            jdbc.update("DELETE FROM `user` WHERE id=21");
        }
    }

    private static <T> List<T> together(Callable<T> action) throws Exception {
        int count = 8;
        var barrier = new CyclicBarrier(count);
        try (var pool = Executors.newFixedThreadPool(count)) {
            var results = IntStream.range(0, count).mapToObj(i -> pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return action.call();
            })).toList();
            List<T> values = new java.util.ArrayList<>();
            for (var result : results) values.add(result.get(30, TimeUnit.SECONDS));
            return values;
        }
    }
}
