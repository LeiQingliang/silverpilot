package com.cecsmsserve.controller;

import com.cecsmsserve.entity.ServiceType;
import com.cecsmsserve.service.IServiceTypeService;
import com.cecsmsserve.util.JWTInterceptor;
import com.cecsmsserve.util.result.CommonResult;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ServiceTypeControllerTests {

    private final IServiceTypeService service = mock(IServiceTypeService.class);
    private final ServiceTypeController controller = new ServiceTypeController(service);

    private MockHttpServletRequest staff(int role) {
        var request = new MockHttpServletRequest();
        request.setAttribute(JWTInterceptor.USER_ROLE_ATTRIBUTE, role);
        return request;
    }

    private ServiceType category() {
        ServiceType category = new ServiceType();
        category.setServiceName("  上门服务  ");
        category.setState(1);
        return category;
    }

    @Test
    void browsingValidatesTheRequestedParent() {
        assertEquals(400, controller.selectAllChildrenByParent(0).getCode());
        assertEquals(400, controller.selectActiveChildrenByParent(-1).getCode());
        verifyNoInteractions(service);
        controller.selectAllChildrenByParent(9);
        controller.selectActiveChildrenByParent(9);
        verify(service).selectAllChildrenByFather(9);
        verify(service).selectChildren1ByFather(9);
    }

    @Test
    void writesRequireAnAdministratorOrCommunityWorker() {
        assertEquals(403, controller.insert(category(), staff(3)).getCode());
        assertEquals(403, controller.update(category(), staff(4)).getCode());
        assertEquals(403, controller.update(category(), new MockHttpServletRequest()).getCode());
        verifyNoInteractions(service);

        var input = category();
        input.setState(null);
        input.setId(9);
        when(service.insert(input)).thenReturn(CommonResult.success(1));
        assertEquals(200, controller.insert(input, staff(2)).getCode());
        assertNull(input.getId());
        assertEquals(1, input.getState());
        assertEquals("上门服务", input.getServiceName());
        verify(service).insert(input);
    }

    @Test
    void invalidNamesStatesImagesAndUpdateIdsAreRejected() {
        var admin = staff(1);
        assertEquals(400, controller.insert(null, admin).getCode());
        var input = category();
        assertEquals(400, controller.update(input, admin).getCode());
        input.setId(0);
        assertEquals(400, controller.update(input, admin).getCode());
        input.setId(8);
        for (String name : new String[]{null, " ", "x".repeat(101)}) {
            input.setServiceName(name);
            assertEquals(400, controller.insert(input, admin).getCode());
        }
        input.setServiceName("x".repeat(100));
        for (Integer state : new Integer[]{null, 2}) {
            input.setState(state);
            assertEquals(400, controller.update(input, admin).getCode());
        }
        input.setState(0);
        input.setImage("x".repeat(501));
        assertEquals(400, controller.update(input, admin).getCode());
        verifyNoInteractions(service);
    }

    @Test
    void updatesPreserveTheTwoLevelCategoryTree() {
        var admin = staff(1);
        var child = category();
        child.setId(8);
        child.setLeaderId(9);
        assertEquals(400, controller.update(child, admin).getCode());
        var parent = category();
        parent.setLeaderId(5);
        when(service.getById(9)).thenReturn(parent);
        assertEquals(400, controller.update(child, admin).getCode());
        parent.setLeaderId(null);
        assertEquals(404, controller.update(child, admin).getCode());
        when(service.getById(8)).thenReturn(child);
        when(service.update(child)).thenReturn(CommonResult.success(1));
        assertEquals(200, controller.update(child, admin).getCode());
        verify(service).update(child);
    }

    @Test
    void aParentWithChildrenCannotBecomeAThirdLevel() {
        var moved = category();
        moved.setId(8);
        moved.setLeaderId(9);
        when(service.getById(9)).thenReturn(category());
        when(service.getById(8)).thenReturn(category());
        when(service.selectAllChildrenByFather(8)).thenReturn(CommonResult.success(List.of(category())));
        assertEquals(400, controller.update(moved, staff(1)).getCode());
        when(service.selectAllChildrenByFather(8)).thenReturn(CommonResult.failed("unavailable"));
        assertEquals(500, controller.update(moved, staff(1)).getCode());
        verify(service, never()).update(moved);
        when(service.selectAllChildrenByFather(8)).thenReturn(CommonResult.success(List.of()));
        when(service.update(moved)).thenReturn(CommonResult.success(1));
        assertEquals(200, controller.update(moved, staff(1)).getCode());
    }

    @Test
    void aCategoryCannotBeItsOwnParent() {
        var category = category();
        category.setId(8);
        category.setLeaderId(8);
        assertEquals(400, controller.update(category, staff(1)).getCode());
        verifyNoInteractions(service);
    }
}
