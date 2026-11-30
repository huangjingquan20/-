<template>
  <div class="admin-layout">
    <Sidebar />
    <div class="admin-body">
      <Navbar />
      <main class="admin-main">
        <div class="admin-container">
          <router-view v-slot="{ Component, route }">
            <Transition name="xq-subpage" mode="out-in">
              <component :is="Component" :key="route.path" />
            </Transition>
          </router-view>
        </div>
      </main>
    </div>
  </div>
</template>

<script setup>
import Sidebar from './Sidebar.vue';
import Navbar from './Navbar.vue';
</script>

<style scoped>
.admin-layout {
  min-height: 100vh;
  background: #f5f8f7;
}
.admin-body {
  min-height: 100vh;
  margin-left: 232px;
  display: flex;
  flex-direction: column;
}
.admin-main {
  flex: 1;
  padding: 24px 32px 44px;
}
.admin-container {
  max-width: 1300px;
  margin: 0 auto;
}
@media (max-width: 860px) {
  .admin-body {
    margin-left: 68px;
  }
  .admin-main {
    padding: 18px 16px 32px;
  }
}
</style>
