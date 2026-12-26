package com.cecsmsserve.controller;

import com.cecsmsserve.util.BusinessTime;
import com.cecsmsserve.entity.Activity;
import com.cecsmsserve.entity.UserActivity;
import com.cecsmsserve.service.IActivityService;
import com.cecsmsserve.service.IUserActivityService;
import com.cecsmsserve.util.JWTInterceptor;
import com.cecsmsserve.util.result.CommonResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserActivityControllerTests {

    private final IUserActivityService registrations = mock(IUserActivityService.class);
    private final IActivityService activities = mock(IActivityService.class);
    private final UserActivityController controller = new UserActivityController(registrations, activities);

    private MockHttpServletRequest member(int role) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(JWTInterceptor.USER_ID_ATTRIBUTE, 17);
        request.setAttribute(JWTInterceptor.USER_ROLE_ATTRIBUTE, role);
        return request;
    }

    @Test
    void onlyActivityManagersMayViewTheRosterOrOtherMembers() {
        var resident = member(4);
        assertEquals(403, controller.selectAll(resident).getCode());
        assertEquals(403, controller.selectAllByPage(1, 10, resident).getCode());
        assertEquals(403, controller.selectAllByUserId(18, resident).getCode());
        assertEquals(403, controller.selectByUserIdAndActivityId(18, 5, resident).getCode());
        assertEquals(403, controller.selectUsersByActivityId(5, member(3)).getCode());
        assertEquals(403, controller.selectAllByUserId(17, new MockHttpServletRequest()).getCode());
        verifyNoInteractions(registrations);

        controller.selectAll(member(1));
        controller.selectAllByPage(2, 10, member(2));
        controller.selectUsersByActivityId(5, member(2));
        controller.selectAllByUserId(18, member(2));
        controller.selectByUserIdAndActivityId(17, 5, resident);
        verify(registrations).selectAll();
        verify(registrations).selectAllByPage(2, 10);
        verify(registrations).selectUserByaId(5);
        verify(registrations).selectAllByuId(18);
        verify(registrations).selectByuIdByaId(17, 5);
    }

    @Test
    void filtersValidateAccessBeforePassingKnownStates() {
        var resident = member(4);
        assertEquals(403, controller.selectByUserIdAndRegistrationState(18, "报名成功", resident).getCode());
        assertEquals(403, controller.selectByUserIdAndActivityState(18, "进行中", resident).getCode());
        assertEquals(400, controller.selectByUserIdAndRegistrationState(17, "未知", resident).getCode());
        assertEquals(400, controller.selectByUserIdAndActivityState(17, "未知", resident).getCode());
        assertEquals(400, controller.selectByUserIdAndRegistrationState(17, "已结束", resident).getCode());
        assertEquals(400, controller.selectByUserIdAndActivityState(17, "已取消报名", resident).getCode());
        verifyNoInteractions(registrations);
        controller.selectByUserIdAndRegistrationState(17, "报名成功", resident);
        controller.selectByUserIdAndActivityState(17, "进行中", resident);
        controller.selectByUserIdAndActivityState(17, "报名截止", resident);
        controller.selectByUserIdAndActivityState(17, "已取消", resident);
        verify(registrations).selectByUIdBymyState(17, "报名成功");
        verify(registrations).selectByUIdByState(17, "进行中");
        verify(registrations).selectByUIdByState(17, "报名截止");
        verify(registrations).selectByUIdByState(17, "已取消");
    }

    @Test
    void newRegistrationUsesCurrentMemberAndServerTime() {
        var input = new UserActivity();
        var resident = member(4);
        assertEquals(401, controller.insert(input, new MockHttpServletRequest()).getCode());
        assertEquals(400, controller.insert(input, resident).getCode());
        input.setaId(0);
        assertEquals(400, controller.insert(input, resident).getCode());
        verifyNoInteractions(registrations);
        input.setId(8);
        input.setaId(5);
        input.setuId(18);
        input.setState("已取消报名");
        controller.insert(input, resident);
        var saved = ArgumentCaptor.forClass(UserActivity.class);
        verify(registrations).insert(saved.capture());
        assertNull(saved.getValue().getId());
        assertNull(saved.getValue().getState());
        assertEquals(17, saved.getValue().getuId());
        assertEquals(5, saved.getValue().getaId());
        assertNotNull(saved.getValue().getEnterDate());
        assertNotNull(saved.getValue().getEnterTime());
    }

    @Test
    void cancellationRequiresAPersistedRegistrationAndItsOwner() {
        var resident = member(4);
        var input = new UserActivity();
        assertEquals(400, controller.update(input, resident).getCode());
        input.setId(-1);
        assertEquals(400, controller.update(input, resident).getCode());
        input.setId(7);
        assertEquals(404, controller.update(input, resident).getCode());
        var saved = new UserActivity();
        saved.setuId(18);
        when(registrations.getById(7)).thenReturn(saved);
        assertEquals(403, controller.update(input, resident).getCode());
        assertEquals(403, controller.update(input, new MockHttpServletRequest()).getCode());
        saved.setuId(17);
        assertEquals(400, controller.update(input, resident).getCode());
        saved.setState("报名成功");
        assertEquals(400, controller.update(input, resident).getCode());
        verifyNoInteractions(activities);
    }

    @Test
    void onlyUpcomingActivitiesCanBeCancelledAndTheStoredActivityIsUsed() {
        var resident = member(4);
        var saved = new UserActivity();
        saved.setId(7);
        saved.setaId(5);
        saved.setuId(17);
        saved.setState("报名成功");
        var input = new UserActivity();
        input.setId(7);
        input.setaId(13);
        input.setState("已取消报名");
        when(registrations.getById(7)).thenReturn(saved);
        assertEquals(404, controller.update(input, resident).getCode());
        var activity = new Activity();
        when(activities.getById(5)).thenReturn(activity);
        assertEquals(400, controller.update(input, resident).getCode());
        activity.setState(1);
        activity.setStartTime(LocalTime.NOON);
        activity.setActivityDate(BusinessTime.today().minusDays(1));
        assertEquals(400, controller.update(input, resident).getCode());
        activity.setActivityDate(BusinessTime.today().plusDays(1));
        for (int state : new int[]{0, 2, 3}) {
            activity.setState(state);
            assertEquals(400, controller.update(input, resident).getCode());
        }
        activity.setState(1);
        when(registrations.cancel(any(UserActivity.class))).thenReturn(CommonResult.success(1));
        assertEquals(200, controller.update(input, resident).getCode());
        var cancelled = ArgumentCaptor.forClass(UserActivity.class);
        verify(registrations).cancel(cancelled.capture());
        assertEquals(7, cancelled.getValue().getId());
        assertEquals(5, cancelled.getValue().getaId());
        assertEquals(17, cancelled.getValue().getuId());
        assertEquals("已取消报名", cancelled.getValue().getState());
    }
}
