package com.cecsmsserve.controller;

import com.cecsmsserve.controller.RecipeOrderController.UpdateStatusRequest;
import com.cecsmsserve.entity.Recipe;
import com.cecsmsserve.entity.RecipeOrder;
import com.cecsmsserve.service.IRecipeOrderService;
import com.cecsmsserve.service.IRecipeService;
import com.cecsmsserve.util.JWTInterceptor;
import com.cecsmsserve.util.result.CommonResult;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RecipeOrderControllerTests {

    private final IRecipeOrderService orders = mock(IRecipeOrderService.class);
    private final IRecipeService recipes = mock(IRecipeService.class);
    private final RecipeOrderController controller = new RecipeOrderController(orders, recipes);

    private MockHttpServletRequest member(int role) {
        var request = new MockHttpServletRequest();
        request.setAttribute(JWTInterceptor.USER_ID_ATTRIBUTE, 17);
        request.setAttribute(JWTInterceptor.USER_ROLE_ATTRIBUTE, role);
        return request;
    }

    private RecipeOrder booking() {
        var input = new RecipeOrder();
        input.setRecipeId(9);
        input.setOrderTime(Date.from(Instant.now().plusSeconds(3600)));
        input.setPeopleCount(2);
        return input;
    }

    @Test
    void missingMealOrPastReservationStopsBeforeLookups() {
        var resident = member(4);
        var input = new RecipeOrder();
        assertEquals(400, controller.placeOrder(null, resident).getCode());
        assertEquals(400, controller.placeOrder(input, resident).getCode());
        input.setRecipeId(0);
        assertEquals(400, controller.placeOrder(input, resident).getCode());
        input.setRecipeId(9);
        assertEquals(400, controller.placeOrder(input, resident).getCode());
        input.setOrderTime(Date.from(Instant.EPOCH));
        assertEquals(400, controller.placeOrder(input, resident).getCode());
        verifyNoInteractions(recipes, orders);
    }

    @Test
    void partySizeAndRemarksAreCheckedBeforeBooking() {
        var input = booking();
        for (Integer count : new Integer[]{null, 0, 21}) {
            input.setPeopleCount(count);
            assertEquals(400, controller.placeOrder(input, member(4)).getCode());
        }
        input.setPeopleCount(20);
        input.setRemark("x".repeat(501));
        assertEquals(400, controller.placeOrder(input, member(4)).getCode());
        verifyNoInteractions(recipes, orders);
    }

    @Test
    void unavailableMealsAreNeverBooked() {
        var input = booking();
        var recipe = new Recipe();
        when(recipes.getRecipeDetail(9)).thenReturn(CommonResult.notFound());
        assertEquals(404, controller.placeOrder(input, member(4)).getCode());
        when(recipes.getRecipeDetail(9)).thenReturn(CommonResult.success(null));
        assertEquals(404, controller.placeOrder(input, member(4)).getCode());
        when(recipes.getRecipeDetail(9)).thenReturn(CommonResult.success(recipe));
        assertEquals(404, controller.placeOrder(input, member(4)).getCode());
        recipe.setStatus(0);
        assertEquals(404, controller.placeOrder(input, member(4)).getCode());
        verifyNoInteractions(orders);
    }

    @Test
    void bookedMealUsesAuthenticatedMemberAndInitialStatus() {
        var input = booking();
        input.setId(341);
        input.setCompleteTime(new Date());
        input.setStatus(1);
        input.setUserId(18);
        input.setPeopleCount(20);
        input.setRemark("x".repeat(500));
        input.setUserName("测试");
        input.setRecipeName("演示");
        input.setRecipeImageUrl("demo");
        var recipe = new Recipe();
        recipe.setStatus(1);
        when(recipes.getRecipeDetail(9)).thenReturn(CommonResult.success(recipe));
        when(orders.placeOrder(input)).thenReturn(CommonResult.success(input));
        assertEquals(200, controller.placeOrder(input, member(4)).getCode());
        assertNull(input.getId());
        assertEquals(17, input.getUserId());
        assertEquals(0, input.getStatus());
        assertNotNull(input.getCreateTime());
        assertNull(input.getCompleteTime());
        assertNull(input.getUserName());
        assertNull(input.getRecipeName());
        assertNull(input.getRecipeImageUrl());
        verify(orders).placeOrder(input);
    }

    @Test
    void onlyMealManagersCanReadTheFullOrderList() {
        assertEquals(403, controller.getAllOrders(1, 10, null, null, member(2)).getCode());
        assertEquals(403, controller.getAllOrders(1, 10, null, null, new MockHttpServletRequest()).getCode());
        verifyNoInteractions(orders);
        controller.getAllOrders(1, 10, null, 0, member(3));
        controller.getMyOrders(1, 5, "粥", 2, member(4));
        verify(orders).getAllOrders(1, 10, null, 0);
        verify(orders).getMyOrders(17, 1, 5, "粥", 2);
    }

    @Test
    void pendingOrdersCanOnlyBeCompletedByManagers() {
        var resident = member(4);
        assertEquals(400, controller.updateOrderStatus(null, resident).getCode());
        for (Integer id : new Integer[]{null, 0}) {
            assertEquals(400, controller.updateOrderStatus(new UpdateStatusRequest(id, 1), resident).getCode());
            assertEquals(400, controller.cancelOrder(id, resident).getCode());
            assertEquals(400, controller.getOrderDetail(id, resident).getCode());
        }
        for (Integer status : new Integer[]{null, -1, 0, 3}) {
            assertEquals(400, controller.updateOrderStatus(new UpdateStatusRequest(7, status), resident).getCode());
        }
        assertEquals(403, controller.updateOrderStatus(new UpdateStatusRequest(7, 1), resident).getCode());
        verifyNoInteractions(orders);
        controller.updateOrderStatus(new UpdateStatusRequest(7, 2), resident);
        controller.updateOrderStatus(new UpdateStatusRequest(8, 1), member(1));
        controller.cancelOrder(9, resident);
        verify(orders).updateOrderStatus(7, 2, 17);
        verify(orders).updateOrderStatus(8, 1, 17);
        verify(orders).cancelOrder(9, 17);
    }

    @Test
    void detailForResidentsUsesTheOwnerScopedService() {
        controller.getOrderDetail(7, member(4));
        verify(orders).getOrderDetail(7, 17);
        assertEquals(404, controller.getOrderDetail(8, member(3)).getCode());
        var existing = booking();
        when(orders.getById(8)).thenReturn(existing);
        assertSame(existing, controller.getOrderDetail(8, member(1)).getResult());
    }
}
