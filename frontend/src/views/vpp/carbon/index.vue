<template>
  <div class="app-container empty-page">
    <div class="card">
      <h3>菜单已拆分</h3>
      <p>请从侧边栏进入「碳排核算」或「减排台账」。</p>
      <el-button type="primary" @click="$router.replace('/carbon/calc')">碳排核算</el-button>
      <el-button @click="$router.replace('/carbon/record')">减排台账</el-button>
    </div>
  </div>
</template>

<script setup name="VppCarbonIndex">
</script>
