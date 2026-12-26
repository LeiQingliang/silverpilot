package com.cecsmsserve.controller;

import com.cecsmsserve.entity.Comment;
import com.cecsmsserve.service.ICommentService;
import com.cecsmsserve.util.JWTInterceptor;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class CommentControllerTests {

    private final ICommentService comments = mock(ICommentService.class);
    private final CommentController controller = new CommentController(comments);

    private MockHttpServletRequest member(int role) {
        var request = new MockHttpServletRequest();
        request.setAttribute(JWTInterceptor.USER_ID_ATTRIBUTE, 17);
        request.setAttribute(JWTInterceptor.USER_ROLE_ATTRIBUTE, role);
        return request;
    }

    @Test
    void managementViewsRequireTheCorrectRoleAndPositiveIds() {
        var resident = member(4);
        var doctor = member(3);
        assertEquals(403, controller.getManagementComments(resident).getCode());
        assertEquals(403, controller.getCommentDetail(1, member(2)).getCode());
        assertEquals(403, controller.getReplies(1, new MockHttpServletRequest()).getCode());
        for (Integer id : new Integer[]{null, 0}) {
            assertEquals(400, controller.getCommentDetail(id, doctor).getCode());
            assertEquals(400, controller.getReplies(id, doctor).getCode());
            assertEquals(400, controller.restoreComment(id, doctor).getCode());
            assertEquals(400, controller.deleteComment(id, doctor).getCode());
        }
        verifyNoInteractions(comments);
        controller.getManagementComments(member(1));
        controller.getCommentDetail(5, doctor);
        controller.getReplies(5, doctor);
        verify(comments).getManagementComments();
        verify(comments).getCommentDetail(5);
        verify(comments).getReplies(5);
    }

    @Test
    void missingSessionNeverReachesPersonalDataOrModeration() {
        var request = new MockHttpServletRequest();
        var post = new Comment();
        assertEquals(401, controller.getMyComments(request).getCode());
        assertEquals(401, controller.addComment(post, request).getCode());
        assertEquals(401, controller.replyComment(post, request).getCode());
        assertEquals(401, controller.deleteComment(5, request).getCode());
        assertEquals(401, controller.restoreComment(5, request).getCode());
        request.setAttribute(JWTInterceptor.USER_ID_ATTRIBUTE, 17);
        assertEquals(401, controller.deleteComment(5, request).getCode());
        assertEquals(401, controller.restoreComment(5, request).getCode());
        verifyNoInteractions(comments);
    }

    @Test
    void commentsAreTrimmedAndBoundToTheSession() {
        var input = new Comment();
        var resident = member(4);
        for (String text : new String[]{null, "  ", "x".repeat(2001)}) {
            input.setContent(text);
            assertEquals(400, controller.addComment(input, resident).getCode());
            assertEquals(400, controller.replyComment(input, resident).getCode());
        }
        verifyNoInteractions(comments);
        input.setId(13);
        input.setUserId(99);
        input.setParentId(4);
        input.setReplyTo(8);
        input.setContent("  " + "x".repeat(2000) + "  ");
        controller.addComment(input, resident);
        var created = ArgumentCaptor.forClass(Comment.class);
        verify(comments).addComment(created.capture());
        assertNull(created.getValue().getId());
        assertNull(created.getValue().getParentId());
        assertNull(created.getValue().getReplyTo());
        assertEquals(17, created.getValue().getUserId());
        assertEquals("x".repeat(2000), created.getValue().getContent());
    }

    @Test
    void repliesUseAnExistingThreadReferenceAndTheCurrentAuthor() {
        var resident = member(4);
        var input = new Comment();
        input.setContent("  谢谢  ");
        input.setUserId(88);
        for (Integer id : new Integer[]{null, 0}) {
            input.setParentId(id);
            assertEquals(400, controller.replyComment(input, resident).getCode());
            input.setParentId(10);
            input.setReplyTo(id);
            assertEquals(400, controller.replyComment(input, resident).getCode());
        }
        verifyNoInteractions(comments);
        input.setReplyTo(25);
        controller.replyComment(input, resident);
        var reply = ArgumentCaptor.forClass(Comment.class);
        verify(comments).replyComment(reply.capture());
        assertEquals(17, reply.getValue().getUserId());
        assertEquals(10, reply.getValue().getParentId());
        assertEquals(25, reply.getValue().getReplyTo());
        assertEquals("谢谢", reply.getValue().getContent());
    }

    @Test
    void readsAndModerationForwardTheCorrectSessionContext() {
        controller.getCommentList();
        controller.getMyComments(member(4));
        controller.deleteComment(8, member(4));
        controller.restoreComment(8, member(3));
        verify(comments).getCommentTree();
        verify(comments).getMyComments(17);
        verify(comments).deleteComment(8, 17, 4);
        verify(comments).restoreComment(8, 17, 3);
    }
}
