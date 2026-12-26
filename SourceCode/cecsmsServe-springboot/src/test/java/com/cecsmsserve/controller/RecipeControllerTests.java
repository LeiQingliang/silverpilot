package com.cecsmsserve.controller;

import com.cecsmsserve.entity.Recipe;
import com.cecsmsserve.service.IRecipeService;
import com.cecsmsserve.util.JWTInterceptor;
import com.cecsmsserve.util.result.CommonResult;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RecipeControllerTests {

    private final IRecipeService recipes = mock(IRecipeService.class);
    private final RecipeController controller = new RecipeController(recipes);

    private MockHttpServletRequest member(int role) {
        var request = new MockHttpServletRequest();
        request.setAttribute(JWTInterceptor.USER_ID_ATTRIBUTE, 17);
        request.setAttribute(JWTInterceptor.USER_ROLE_ATTRIBUTE, role);
        return request;
    }

    @Test
    void editsAreRestrictedToMealManagers() {
        var input = new Recipe();
        assertEquals(403, controller.saveRecipe(input, member(4)).getCode());
        assertEquals(403, controller.updateRecipe(input, member(2)).getCode());
        assertEquals(403, controller.deleteRecipe(1, new MockHttpServletRequest()).getCode());
        verifyNoInteractions(recipes);
    }

    @Test
    void managerMustSupplyValidFieldsAndIds() {
        var admin = member(1);
        var input = new Recipe();
        assertEquals(400, controller.saveRecipe(null, admin).getCode());
        for (Integer id : new Integer[]{null, 0}) {
            input.setId(id);
            assertEquals(400, controller.getRecipeDetail(id).getCode());
            assertEquals(400, controller.deleteRecipe(id, admin).getCode());
            assertEquals(400, controller.updateRecipe(input, admin).getCode());
        }
        for (String name : new String[]{null, " ", "x".repeat(101)}) {
            input.setName(name);
            assertEquals(400, controller.saveRecipe(input, admin).getCode());
        }
        input.setName("x".repeat(100));
        input.setImageUrl("x".repeat(501));
        assertEquals(400, controller.saveRecipe(input, admin).getCode());
        input.setImageUrl("x".repeat(500));
        input.setSuitableCrowd("x".repeat(101));
        assertEquals(400, controller.saveRecipe(input, admin).getCode());
        verifyNoInteractions(recipes);
    }

    @Test
    void creationUsesSessionOwnerAndEditsDoNotReplaceOwnershipOrStatus() {
        var input = new Recipe();
        input.setId(7);
        input.setCreateUserId(9);
        input.setStatus(0);
        input.setName("小米粥");
        input.setSuitableCrowd("x".repeat(100));
        when(recipes.saveRecipe(input)).thenReturn(CommonResult.success(1));
        assertEquals(200, controller.saveRecipe(input, member(3)).getCode());
        assertNull(input.getId());
        assertEquals(17, input.getCreateUserId());
        assertEquals(1, input.getStatus());

        input.setId(11);
        when(recipes.updateRecipe(input)).thenReturn(CommonResult.success(1));
        assertEquals(200, controller.updateRecipe(input, member(1)).getCode());
        assertNull(input.getCreateUserId());
        assertNull(input.getStatus());
        controller.deleteRecipe(11, member(3));
        verify(recipes).deleteRecipe(11);
    }
}
