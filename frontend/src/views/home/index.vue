<script setup lang="ts">
import { computed } from 'vue';
import { useRouter } from 'vue-router';
import { useAuthStore } from '@/store/modules/auth';

const router = useRouter();
const authStore = useAuthStore();

const userName = computed(() => authStore.userInfo.userName || '用户');

const stats = [
  { label: '客户总数', value: '--', hint: 'M1 接入' },
  { label: '合同总额', value: '--', hint: 'M1 接入' },
  { label: '待收款', value: '--', hint: 'M4 接入' },
  { label: '今日待办', value: '--', hint: 'M6 接入' }
];

const shortcuts = [
  { label: '用户管理', desc: '账号、角色、状态', path: '/system/user' },
  { label: '角色管理', desc: '权限与数据范围', path: '/system/role' },
  { label: '菜单管理', desc: '目录、菜单、按钮', path: '/system/menu' }
];

function go(path: string) {
  router.push(path);
}
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="flex flex-wrap items-center justify-between gap-16px">
        <div>
          <h2 class="m-0 text-22px">华工 ERP 工作台</h2>
          <p class="mt-8px mb-0 text-14px text-#888">
            你好，{{ userName }}。M0 平台基座已就绪，客户/合同等业务模块即将接入。
          </p>
        </div>
        <NTag type="success" round>系统运行正常</NTag>
      </div>
    </NCard>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi v-for="item in stats" :key="item.label" span="12 m:6">
        <NCard :bordered="false" class="card-wrapper">
          <div class="text-13px text-#888">{{ item.label }}</div>
          <div class="mt-8px text-26px font-600">{{ item.value }}</div>
          <div class="mt-4px text-12px text-#aaa">{{ item.hint }}</div>
        </NCard>
      </NGi>
    </NGrid>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi span="24 m:14">
        <NCard title="快捷入口" :bordered="false" class="card-wrapper">
          <div class="flex flex-wrap gap-12px">
            <NButton v-for="item in shortcuts" :key="item.path" secondary @click="go(item.path)">
              {{ item.label }}
            </NButton>
          </div>
          <div class="mt-16px flex flex-col gap-8px">
            <div v-for="item in shortcuts" :key="item.path" class="flex items-center justify-between text-14px">
              <span>{{ item.label }}</span>
              <span class="text-#888">{{ item.desc }}</span>
            </div>
          </div>
        </NCard>
      </NGi>
      <NGi span="24 m:10">
        <NCard title="当前进度" :bordered="false" class="card-wrapper">
          <NSteps :current="4" vertical>
            <NStep title="M0-01 工程初始化" status="finish" />
            <NStep title="M0-02 ~ M0-05 基座与权限" status="finish" />
            <NStep title="M0-06 ~ M0-07 系统管理" status="finish" />
            <NStep title="M0-08 前端接入" status="process" />
            <NStep title="M1 客户/合同" status="wait" />
          </NSteps>
        </NCard>
      </NGi>
    </NGrid>
  </div>
</template>
