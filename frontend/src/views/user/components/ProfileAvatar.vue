<template>
  <div class="profile-avatar-control">
    <el-dropdown trigger="click" @command="handleAvatarCommand">
      <button
          class="avatar-action-trigger"
          type="button"
          :disabled="avatarSaving"
          aria-label="头像操作"
      >
        <el-avatar :size="104" :src="userStore.avatarUrl" :icon="UserFilled" class="profile-avatar" />
        <span v-if="avatarSaving" class="avatar-saving-mask">上传中</span>
      </button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item command="view">查看头像</el-dropdown-item>
          <el-dropdown-item command="change" :disabled="avatarSaving">修改头像</el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
    <input
        ref="avatarInputRef"
        class="avatar-file-input"
        type="file"
        accept="image/jpeg,image/png"
        @change="handleAvatarPicked"
    >
    <el-dialog
        v-model="avatarPreviewVisible"
        class="avatar-preview-dialog"
        title="查看头像"
        width="min(420px, calc(100vw - 32px))"
        :close-on-click-modal="true"
        :close-on-press-escape="true"
    >
      <div class="avatar-preview-body" @click="avatarPreviewVisible = false">
        <img
            v-if="userStore.avatarUrl"
            class="avatar-preview-image"
            :src="userStore.avatarUrl"
            alt="当前头像"
            @click.stop
        >
        <el-empty v-else description="暂无头像" @click.stop />
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { UserFilled } from '@element-plus/icons-vue'
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { updateProfile } from '@/api/user'
import { useUserStore } from '@/store/user'

const userStore = useUserStore()
const avatarSaving = ref(false)
const avatarPreviewVisible = ref(false)
const avatarInputRef = ref<HTMLInputElement>()

function handleAvatarCommand(command: 'view' | 'change') {
  if (command === 'view') {
    avatarPreviewVisible.value = true
    return
  }

  if (command === 'change') {
    avatarInputRef.value?.click()
  }
}

function validateAvatarFile(file: File) {
  if (!['image/jpeg', 'image/png'].includes(file.type)) {
    ElMessage.error('头像仅支持 JPG/PNG 格式')
    return false
  }

  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('头像图片不能超过5MB')
    return false
  }

  return true
}

async function handleAvatarPicked(event: Event) {
  const input = event.target
  if (!(input instanceof HTMLInputElement)) return
  const file = input.files?.[0]
  input.value = ''
  if (!file || !validateAvatarFile(file)) return

  avatarSaving.value = true
  try {
    await updateProfile({ avatar: file })
    await userStore.fetchUserInfo()
    userStore.updateAvatarUrl(URL.createObjectURL(file))
    ElMessage.success('头像已更新')
  } catch {
    // error handled by interceptor
  } finally {
    avatarSaving.value = false
  }
}

</script>

<style scoped>
.profile-avatar-control {
  display: contents;
}

.profile-avatar {
  flex: 0 0 auto;
  box-shadow: var(--app-shadow-raised);
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.profile-avatar :deep(.el-icon) {
  font-size: 46px;
}

.avatar-action-trigger {
  width: 104px;
  height: 104px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  color: inherit;
  background: transparent;
  cursor: pointer;
}

.avatar-action-trigger:hover:not(:disabled) .profile-avatar,
.avatar-action-trigger:focus-visible .profile-avatar {
  transform: translateY(-2px);
  box-shadow: var(--app-shadow-raised);
}

.avatar-action-trigger:focus-visible {
  outline: 3px solid var(--app-focus-ring);
  outline-offset: 4px;
}

.avatar-action-trigger:disabled {
  cursor: wait;
}

.avatar-saving-mask {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: var(--el-color-primary);
  font-size: 13px;
  line-height: 1;
  font-weight: 700;
}

.avatar-file-input {
  display: none;
}

:deep(.avatar-preview-dialog) {
  border-radius: 8px;
}

:deep(.avatar-preview-dialog .el-dialog__header) {
  padding: 20px 24px 12px;
  margin-right: 0;
}

:deep(.avatar-preview-dialog .el-dialog__title) {
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 700;
}

:deep(.avatar-preview-dialog .el-dialog__body) {
  padding: 12px 24px 24px;
}

.avatar-preview-body {
  min-height: 260px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: 8px;
  background: var(--el-bg-color-page);
}

.avatar-preview-image {
  display: block;
  width: 100%;
  max-height: 320px;
  object-fit: contain;
}

</style>
