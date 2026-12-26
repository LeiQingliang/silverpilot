package com.cecsmsserve.service;

import com.cecsmsserve.entity.RecipeOrder;
import com.cecsmsserve.entity.User;
import com.cecsmsserve.mapper.RecipeOrderMapper;
import com.cecsmsserve.service.impl.RecipeOrderServiceImpl;
import com.cecsmsserve.util.result.CommonResult;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RecipeOrderServiceImplTests {

    @Test
    void ordinaryUserCannotCompleteAnOrder() {
        RecipeOrderMapper mapper = mock(RecipeOrderMapper.class);
        IUserService userService = mock(IUserService.class);
        RecipeOrder pending = pendingOrder(7, 17);
        User user = new User();
        user.setId(17);
        user.setRoleId(4);
        when(mapper.selectById(7)).thenReturn(pending);
        when(userService.getById(17)).thenReturn(user);

        CommonResult<Void> result = new RecipeOrderServiceImpl(mapper, userService)
                .updateOrderStatus(7, 1, 17);

        assertEquals(403, result.getCode());
        verify(mapper, never()).updateOrderStatus(7, 1);
    }

    @Test
    void ownerCanAtomicallyCancelAPendingOrder() {
        RecipeOrderMapper mapper = mock(RecipeOrderMapper.class);
        IUserService userService = mock(IUserService.class);
        when(mapper.selectById(7)).thenReturn(pendingOrder(7, 17));
        when(mapper.updateOrderStatus(7, 2)).thenReturn(1);

        CommonResult<Void> result = new RecipeOrderServiceImpl(mapper, userService)
                .cancelOrder(7, 17);

        assertEquals(200, result.getCode());
        verify(mapper).updateOrderStatus(7, 2);
    }

    @Test
    void bookingRequiresAFutureTimeAndSupportedPartySize() {
        var mapper = mock(RecipeOrderMapper.class);
        var service = new RecipeOrderServiceImpl(mapper, mock(IUserService.class));
        var input = new RecipeOrder();
        assertEquals(400, service.placeOrder(null).getCode());
        assertEquals(400, service.placeOrder(input).getCode());
        input.setUserId(17);
        assertEquals(400, service.placeOrder(input).getCode());
        input.setRecipeId(9);
        assertEquals(400, service.placeOrder(input).getCode());
        input.setOrderTime(Date.from(Instant.EPOCH));
        assertEquals(400, service.placeOrder(input).getCode());
        input.setOrderTime(Date.from(Instant.now().plusSeconds(3600)));
        for (Integer count : new Integer[]{null, 0, 21}) {
            input.setPeopleCount(count);
            assertEquals(400, service.placeOrder(input).getCode());
        }
        input.setPeopleCount(1);
        input.setRemark("x".repeat(501));
        assertEquals(400, service.placeOrder(input).getCode());
        verifyNoInteractions(mapper);

        input.setRemark("x".repeat(500));
        input.setId(7);
        input.setCompleteTime(new Date());
        input.setStatus(2);
        when(mapper.insert(input)).thenReturn(1);
        assertEquals(200, service.placeOrder(input).getCode());
        assertNull(input.getId());
        assertNull(input.getCompleteTime());
        assertEquals(0, input.getStatus());
        assertNotNull(input.getCreateTime());
        assertEquals(input.getCreateTime(), input.getUpdateTime());
    }

    @Test
    void invalidFiltersStopBeforeQueryAndPagingIsBounded() {
        var mapper = mock(RecipeOrderMapper.class);
        var service = new RecipeOrderServiceImpl(mapper, mock(IUserService.class));
        assertEquals(401, service.getMyOrders(null, 1, 20, null, null).getCode());
        assertEquals(400, service.getMyOrders(17, 1, 20, "x".repeat(101), null).getCode());
        assertEquals(400, service.getAllOrders(1, 20, null, -1).getCode());
        assertEquals(400, service.getAllOrders(1, 20, null, 3).getCode());
        verifyNoInteractions(mapper);
        service.getMyOrders(17, 0, 400, "  粥  ", 1);
        verify(mapper).selectUserOrders(argThat(page -> page.getCurrent() == 1 && page.getSize() == 100),
                eq(17), eq("粥"), eq(1));
        service.getAllOrders(null, null, " ", null);
        verify(mapper).selectAllOrders(argThat(page -> page.getCurrent() == 1 && page.getSize() == 10),
                isNull(), isNull());
    }

    @Test
    void statusChangesRecheckOwnerAndCurrentState() {
        var mapper = mock(RecipeOrderMapper.class);
        var users = mock(IUserService.class);
        var service = new RecipeOrderServiceImpl(mapper, users);
        assertEquals(400, service.updateOrderStatus(null, 1, 17).getCode());
        assertEquals(400, service.updateOrderStatus(7, 2, null).getCode());
        for (Integer status : new Integer[]{null, 0, 3}) {
            assertEquals(400, service.updateOrderStatus(7, status, 17).getCode());
        }
        assertEquals(404, service.updateOrderStatus(7, 1, 17).getCode());
        var order = pendingOrder(7, 18);
        when(mapper.selectById(7)).thenReturn(order);
        assertEquals(401, service.updateOrderStatus(7, 1, 17).getCode());
        var current = new User();
        current.setRoleId(4);
        when(users.getById(17)).thenReturn(current);
        assertEquals(403, service.updateOrderStatus(7, 2, 17).getCode());
        current.setRoleId(3);
        order.setStatus(2);
        assertEquals(400, service.updateOrderStatus(7, 1, 17).getCode());
        verify(mapper, never()).updateOrderStatus(7, 1);
        order.setStatus(0);
        when(mapper.updateOrderStatus(7, 1)).thenReturn(1, 0);
        assertEquals(200, service.updateOrderStatus(7, 1, 17).getCode());
        assertEquals(400, service.updateOrderStatus(7, 1, 17).getCode());
    }

    @Test
    void onlyTheOwnerCanReadOrCancelAPendingOrder() {
        var mapper = mock(RecipeOrderMapper.class);
        var service = new RecipeOrderServiceImpl(mapper, mock(IUserService.class));
        for (Integer id : new Integer[]{null, -1}) {
            assertEquals(400, service.getOrderDetail(id, 17).getCode());
            assertEquals(400, service.cancelOrder(id, 17).getCode());
        }
        assertEquals(400, service.getOrderDetail(7, null).getCode());
        assertEquals(400, service.cancelOrder(7, null).getCode());
        assertEquals(404, service.getOrderDetail(7, 17).getCode());
        assertEquals(404, service.cancelOrder(7, 17).getCode());
        var order = pendingOrder(7, 17);
        when(mapper.selectById(7)).thenReturn(order);
        assertEquals(403, service.getOrderDetail(7, 18).getCode());
        assertEquals(403, service.cancelOrder(7, 18).getCode());
        assertEquals(200, service.getOrderDetail(7, 17).getCode());
        order.setStatus(1);
        assertEquals(400, service.cancelOrder(7, 17).getCode());
        verify(mapper, never()).updateOrderStatus(7, 2);
        order.setStatus(0);
        when(mapper.updateOrderStatus(7, 2)).thenReturn(0);
        assertEquals(400, service.cancelOrder(7, 17).getCode());
    }

    private RecipeOrder pendingOrder(int id, int userId) {
        RecipeOrder order = new RecipeOrder();
        order.setId(id);
        order.setUserId(userId);
        order.setStatus(0);
        return order;
    }
}
