<template>
  <div class="vpp-twin-page">
    <iframe
      class="vpp-twin-frame"
      src="/vpp-twin/index.html"
      title="3D 模拟沙盘"
    />
  </div>
</template>

<style scoped>
.vpp-twin-page {
  width: 100%;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  background: #061525;
}

.vpp-twin-frame {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
}
</style>
