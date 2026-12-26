<template>
    <el-dialog
        width="min(92vw, 610px)"
        v-model="dialogVisible"
        :title="userStore.isEdit ? '修改医护工作者' : '添加医护工作者'"
        :before-close="handleClose"
        :destroy-on-close="true"
        :close-on-press-escape="!userStore.saving"
        :show-close="!userStore.saving"
        draggable
        center
        align-center
        append-to-body
        :z-index="3000"
        :lock-scroll="true"
        :close-on-click-modal="false"
    >
        <el-alert v-if="formData.readOnlyDemo" type="info" :closable="false" title="只读演示账号不能修改人员资料。" />
        <el-form :disabled="userStore.saving || formData.readOnlyDemo === true" :model="formData" ref="ruleFormRef" :rules="rules" status-icon>
            <el-form-item label="用户名" prop="username" label-width="30%">
                <el-input v-model.trim="formData.username" class="input" placeholder="5-32位字母、数字或下划线" style="width: 70%" />
            </el-form-item>
            <el-form-item v-if="!isEdit" label="密码" prop="password" label-width="30%">
                <el-input type="password" v-model="formData.password" placeholder="至少8个字符，最多72字节" class="input"
                    show-password style="width: 70%" />
            </el-form-item>
            <el-form-item label="姓名" prop="name" label-width="30%">
                <el-input v-model="formData.name" class="input" placeholder="请输入姓名" style="width: 70%" />
            </el-form-item>
            <el-form-item label="性别" prop="sex" label-width="30%">
                <el-input v-model="formData.sex" class="input" placeholder="请输入性别" style="width: 70%" />
            </el-form-item>
            <el-form-item label="手机号码" prop="telephone" label-width="30%">
                <el-input v-model="formData.telephone" class="input" placeholder="请输入11位手机号" style="width: 70%" />
            </el-form-item>
        </el-form>
        <template #footer>
            <span class="dialog-footer">
                <el-button type="primary" :loading="userStore.saving" :disabled="formData.readOnlyDemo === true" @click="onSubmit(ruleFormRef)">
                    {{ userStore.isEdit ? '保存修改' : '注册' }}
                </el-button>
                <el-button :disabled="userStore.saving || formData.readOnlyDemo === true" @click="resetForm(ruleFormRef)">重置</el-button>
            </span>
        </template>
    </el-dialog>
</template>

<script setup>
import { newUsernameRules, newPasswordRules } from '@/utils/accountRules.js'
import { phoneRules } from '@/utils/profile.js'
import { ref, reactive } from 'vue'
import { storeToRefs } from "pinia";
import { useUserStore } from "../../../stores/user.js";
const userStore = useUserStore()
const { formData, dialogVisible, isEdit } = storeToRefs(userStore)

const ruleFormRef = ref()
const onSubmit = async (formEl) => {
    if (!formEl || userStore.saving || formData.value.readOnlyDemo) return
    if (await formEl.validate().catch(() => false)) await userStore.submitUser(3)
}

const resetForm = (formEl) => {
    if (!formEl) return
    formEl.resetFields()
}

const handleClose = (done) => {
    if (!userStore.saving) done()
}

const rules = reactive({
    username: newUsernameRules,
    name: [
        {
            required: true,
            message: '请输入真实姓名',
            trigger: 'blur'
        }
    ],
    sex: [
        {
            required: true,
            message: '请选择性别',
            trigger: 'change'
        }
    ],
    telephone: phoneRules(() => userStore.original.telephone),
    password: newPasswordRules,
})
</script>
