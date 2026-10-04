<template>
  <main class="not-found">
    <div class="card">
      <p class="code">404</p>
      <h1>这个页面走丢了</h1>
      <p class="copy">你访问的地址不存在，可能已经被移动或删除了。</p>
      <div class="actions">
        <el-button type="primary" @click="$router.replace('/')">回到首页</el-button>
        <el-button @click="$router.replace('/knowledge')">浏览知识库</el-button>
      </div>
    </div>
  </main>
</template>

<style scoped>
.not-found {
  display: grid;
  min-height: 100vh;
  place-items: center;
  padding: 24px;
  background:
    radial-gradient(circle at 20% 20%, #eef2ff, transparent 34%),
    linear-gradient(135deg, #f8fafc, #f5f3ff);
}
.card {
  width: min(100%, 420px);
  padding: 44px 36px;
  border-radius: 18px;
  background: #fff;
  box-shadow: 0 18px 45px rgba(15, 23, 42, 0.08);
  text-align: center;
}
.code {
  margin: 0;
  color: #6366f1;
  font-size: 52px;
  font-weight: 800;
  letter-spacing: 2px;
}
h1 {
  margin: 8px 0 10px;
  color: #1e293b;
  font-size: 20px;
}
.copy {
  margin: 0 0 24px;
  color: #64748b;
  font-size: 13px;
  line-height: 1.7;
}
.actions {
  display: flex;
  gap: 12px;
  justify-content: center;
}
</style>
