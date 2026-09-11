<template>
  <div class="app-container empty-page">
    <div class="card">
      <h3>菜单已拆分</h3>
      <p>请从侧边栏进入「收益模拟测算」或「结算台账」。</p>
      <el-button type="primary" @click="$router.replace('/settle/sim')">收益模拟测算</el-button>
      <el-button @click="$router.replace('/settle/detail')">结算台账</el-button>
    </div>
  </div>
</template>

<script setup name="VppSettleIndex">
</script>
