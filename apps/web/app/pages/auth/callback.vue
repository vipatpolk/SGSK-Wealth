<script setup lang="ts">
useSeoMeta({
  title: 'Signing In — SGSK Wealth',
  robots: 'noindex, nofollow',
});

const { t } = useI18n();
const { handleAuthCallback } = useAuth();
onMounted(async () => {
  await handleAuthCallback();
  await navigateTo('/');
});
</script>

<template>
  <LoadingScreen variant="inline" :title="t('auth.completingSignIn')" />
</template>
