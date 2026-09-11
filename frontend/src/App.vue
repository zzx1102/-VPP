<template>
  <router-view />
</template>

<script setup>
import useSettingsStore from '@/store/modules/settings'
import { handleThemeStyle } from '@/utils/theme'
import { useDark } from '@vueuse/core'

onMounted(() => {
  const isDark = useDark({ initialValue: 'dark' })
  isDark.value = true
  const settings = useSettingsStore()
  settings.isDark = true
  if (!settings.theme || settings.theme.toLowerCase() === '#409eff') {
    settings.theme = '#3aa0d8'
  }
  nextTick(() => {
    handleThemeStyle(settings.theme)
  })
})
</script>
