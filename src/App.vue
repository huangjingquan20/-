<template>
  <RouteProgressBar />
  <router-view v-slot="{ Component, route }">
    <Transition name="xq-page" mode="out-in">
      <component :is="Component" :key="route.path.startsWith('/back') ? '/back' : route.path" />
    </Transition>
  </router-view>
  <GlobalClickRipple />
</template>

<script setup>
import GlobalClickRipple from './components/GlobalClickRipple.vue';
import RouteProgressBar from './components/RouteProgressBar.vue';
</script>
