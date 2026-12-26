<template>
  <!-- 新增/编辑服务类型 -->
  <el-dialog
    v-model="dialogVisible"
    :title="dialogTitle"
    align-center
    width="min(500px, 94vw)"
    :before-close="cancelDialog"
    :show-close="!savingType && !uploading"
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    :destroy-on-close="true"
    :append-to-body="true"
    :modal-append-to-body="true"
    modal-class="topmost-dialog no-animate-dialog"
  >
    <el-form :model="formdata" label-position="top" :disabled="savingType" @submit.prevent="toSave">
      <el-form-item label="服务类型名称">
        <el-input v-model="formdata.serviceName" maxlength="100" autocomplete="off" />
      </el-form-item>
      <el-form-item
        label="服务图片"
        v-if="dialogTitle == '编辑服务子类别' || dialogTitle == '新增服务子类别'"
      >
        <el-upload
          class="avatar-uploader"
          name="imageFile"
          :action="action"
          :disabled="savingType || uploading"
          accept="image/jpeg,image/png,image/gif"
          :on-error="handleImageError"
          :headers="uploadHeaders"
          :show-file-list="false"
          :on-success="handleImageSuccess"
          :before-upload="beforeAvatarUpload"
        >
          <span v-if="uploading" role="status">正在上传…</span>
          <el-image v-else-if="formdata.image" :src="formdata.image" fit="cover" class="avatar" alt="更换服务图片" />
          <span v-else class="upload-prompt"><el-icon><Plus /></el-icon>上传服务图片</span>
        </el-upload>
      </el-form-item>
      <el-form-item label="状态">
        <el-radio-group v-model="formdata.state">
          <el-radio :value="0">禁用</el-radio>
          <el-radio :value="1">启用</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>
    <template #footer>
      <span class="dialog-footer">
        <el-button :disabled="savingType || uploading" @click="cancelDialog">取消</el-button>
        <el-button type="primary" :disabled="uploading" :loading="savingType" @click="toSave">提交</el-button>
      </span>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { storeToRefs } from "pinia";
import { useServicetypeStore } from "../../../stores/servicetype.js";
import { prepareImageUpload } from '../../../utils/upload.js'

const servicetypeStore = useServicetypeStore()
const { formdata, dialogTitle, dialogVisible, savingType } = storeToRefs(servicetypeStore)

const uploading = ref(false)
const action = '/api/upload/image'
const uploadToken = sessionStorage.getItem('token') || localStorage.getItem('token')
const uploadHeaders = uploadToken ? { Authorization: `Bearer ${uploadToken}` } : {}
const handleImageError = () => {
  uploading.value = false
  ElMessage.error('图片上传失败，请重试')
}
const handleImageSuccess = (res) => {
  uploading.value = false
  if (res?.code === 200 && res.result) {
    servicetypeStore.formdata.image = res.result
  } else {
    ElMessage.error(res?.msg || '图片上传失败')
  }
}

const beforeAvatarUpload = async (file) => {
  if (uploading.value || savingType.value) return false
  uploading.value = true
  try {
    return await prepareImageUpload(file)
  } catch (error) {
    uploading.value = false
    ElMessage.error(error.message || '图片处理失败')
    return false
  }
}

const cancelDialog = () => {
  if (savingType.value || uploading.value) return
  servicetypeStore.dialogVisible = false
  servicetypeStore.dialogTitle = ''
  servicetypeStore.formdata = {}
}

const toSave = () => {
  if (!uploading.value) servicetypeStore.save()
}
</script>

<style scoped>
.avatar-uploader { width: 100%; }
.avatar-uploader :deep(.el-upload) {
  min-height: 92px;
  width: 100%;
  background: var(--sp-surface-muted);
  border: 1px dashed var(--el-border-color);
  border-radius: 12px;
  color: var(--sp-brand-strong);
  overflow: hidden;
}
.avatar-uploader :deep(.el-upload:hover) { border-color: var(--el-color-primary); }
.avatar { width: 100%; height: 136px; }
.upload-prompt { display: flex; align-items: center; gap: 8px; font-weight: 600; }
</style>

<!-- 全局样式：禁用弹窗动画，确保最顶层 -->
<style>
/* 弹窗本身禁用动画 */
.no-animate-dialog .el-dialog {
  animation: none !important;
  transition: none !important;
}
.no-animate-dialog .el-overlay-dialog {
  overflow: auto;
}
/* 所有浮层禁用动画，防止闪烁 */
.el-picker__popper,
.el-date-picker,
.el-time-panel,
.el-select__popper {
  animation: none !important;
  transition: none !important;
}
/* 强制最顶层 */
.topmost-dialog {
  z-index: 3000 !important;
}
.topmost-dialog .el-dialog {
  z-index: 3001 !important;
}
.el-select__popper,
.el-picker__popper {
  z-index: 3100 !important;
}
</style>
