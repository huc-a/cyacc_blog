<script setup lang="ts">
import type { SiteSettings } from '~/types'
defineProps<{ site: SiteSettings }>()
</script>
<template>
  <section class="glass panel profile">
    <div class="profile-art">
      <img
        v-if="site.avatarAssetId"
        :src="'/api/public/media/' + site.avatarAssetId"
        :alt="site.author + '的头像'"
        width="64"
        height="64"
      />
      <span v-else aria-hidden="true">{{ Array.from(site.author)[0] }}</span>
      <h2>{{ site.author }}</h2>
    </div>
    <p>{{ site.bio }}</p>
    <div class="profile-contacts">
      <NuxtLink to="/about">关于我 ↗</NuxtLink>
      <a v-if="site.github" :href="site.github" target="_blank" rel="noopener noreferrer" aria-label="GitHub">
        <SiteIcon name="github" />
      </a>
      <a v-if="site.email" :href="'mailto:' + site.email" aria-label="邮箱"><SiteIcon name="mail" /></a>
    </div>
  </section>
</template>
