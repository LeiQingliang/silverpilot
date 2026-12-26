<template>
    <el-dialog
        width="min(92vw, 610px)"
        v-model="dialogVisible"
        :title="userStore.isEdit ? '修改用户信息' : '添加新用户'"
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
            <el-form-item label="年龄" prop="age" label-width="30%">
                <el-input v-model.number="formData.age" :disabled="isEdit && !!formData.birthday" type="number" class="input" placeholder="请输入年龄" style="width: 70%" />
            </el-form-item>
            <el-form-item label="手机号码" prop="telephone" label-width="30%">
                <el-input v-model="formData.telephone" class="input" placeholder="请输入11位手机号" style="width: 70%" />
            </el-form-item>
            <el-form-item label="现住址" prop="address" label-width="30%">
                <el-input v-model="formData.address" class="input" placeholder="请输入地址" style="width: 70%" />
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
    if (await formEl.validate().catch(() => false)) await userStore.submitUser(4)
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
    password: newPasswordRules,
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
    age: [
        {
            required: true,
            message: '请输入年龄',
            trigger: 'blur'
        },
        {
            type: 'number',
            min: 0,
            max: 150,
            message: '年龄必须是0-150之间的数字',
            trigger: 'blur'
        }
    ],
    telephone: phoneRules(() => userStore.original.telephone),
    address: [
        {
            required: true,
            message: '请输入地址',
            trigger: 'blur'
        }
    ]
})
</script>
