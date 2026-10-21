<template>
  <div class="vpp-twin-page">
    <iframe
      ref="twinFrameRef"
      class="vpp-twin-frame"
      src="/vpp-twin/index.html"
      title="3D 模拟沙盘"
      @load="syncTwinConfig"
    />
  </div>
</template>

<script setup>
const twinFrameRef = ref(null)

function syncTwinConfig() {
  const frame = twinFrameRef.value
  if (!frame?.contentWindow) return
  frame.contentWindow.postMessage({
    type: 'vpp-config',
    apiBase: import.meta.env.VITE_APP_BASE_API,
  }, '*')
}
</script>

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
