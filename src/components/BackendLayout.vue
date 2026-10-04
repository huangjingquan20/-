<template>
  <div class="common-layout">
    <el-container class="app-shell">
      <Sidebar />
      <main class="main-shell">
        <div class="page-main">
          <router-view />
        </div>
      </main>
    </el-container>
  </div>
</template>

<script setup>
import Sidebar from './Sidebar.vue';
</script>

<style>
body {
  margin: 0;
  padding: 0;
}
.common-layout,
.app-shell {
  min-height: 100vh;
}
.app-shell {
  display: block;
}
.main-shell {
  min-width: 0;
  margin-left: 248px;
  width: calc(100% - 248px);
}
.page-main {
  min-height: 100vh;
  padding: 24px;
  background: #f3f6f8;
}
@media (max-width: 800px) {
  .main-shell {
    margin-left: 76px;
    width: calc(100% - 76px);
  }
  .page-main {
    padding: 20px 16px 32px;
  }
}
</style>
