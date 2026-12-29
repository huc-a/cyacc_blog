<script setup lang="ts">
import type { SiteAppearance, SiteSettings } from '~/types'
import { displayModes, palette, resolveAppearance } from '~/utils/appearance'

const props = defineProps<{ site: SiteSettings }>()
const emit = defineEmits<{ change: [value: SiteAppearance] }>()
const groups = [
  ['banner', '首页横幅', [['coast', '夏日海岸'], ['wallpaper', '站点壁纸'], ['plain', '简洁']]],
  ['color', '主题色', palette],
  ['mode', '明暗模式', displayModes]
] as const
const preview = computed(() => resolveAppearance(props.site, undefined))
const wallpaper = computed(() =>
  preview.value.banner === 'wallpaper' ? `url("/api/admin/media/${props.site.backgroundAssetId}/file")` : undefined
)
</script>

<template>
  <div class="appearance-settings">
    <div class="choices">
      <fieldset v-for="[key, title, options] in groups" :key="key">
        <legend>{{ title }}</legend>
        <div class="options" :class="{ colors: key === 'color' }">
          <label v-for="[value, name] in options" :key="value">
            <input
              type="radio"
              :name="key"
              :value="value"
              :checked="site.appearance[key] === value"
              @change="emit('change', { ...site.appearance, [key]: value })"
            />
            <span class="option">
              <span v-if="key === 'color'" class="swatch" :data-color="value">
                <SiteIcon v-if="site.appearance.color === value" name="check" />
              </span>
              <SiteIcon v-else-if="key === 'mode' && value !== 'system'" :name="value === 'dark' ? 'moon' : 'sun'" />
              {{ name }}
            </span>
          </label>
        </div>
      </fieldset>
    </div>
    <figure>
      <figcaption>首页预览</figcaption>
      <div
        role="img"
        aria-label="首页外观预览"
        class="homepage-sample"
        :data-banner="preview.banner"
        :data-color="preview.color"
        :data-mode="preview.mode"
        :style="{ '--artwork': wallpaper }"
      >
        <div class="sample-nav"><b>{{ site.name }}</b><SiteIcon name="search" /><SiteIcon name="palette" /></div>
        <div class="sample-banner">
          <strong>{{ site.headline }}</strong>
          <span>{{ site.subtitle || site.description }}</span>
        </div>
        <div class="sample-tabs"><b><SiteIcon name="home" />最新</b>全部<SiteIcon name="forward" /></div>
      </div>
    </figure>
  </div>
  <p class="banner-hint" role="status">
    <template v-if="preview.banner !== site.appearance.banner">尚未上传站点壁纸，首页暂时展示夏日海岸。</template>
    <template v-else-if="preview.banner === 'plain'">简洁模式只显示首页标题和副标题，不展示横幅图片。</template>
    <template v-else-if="preview.banner === 'wallpaper'">首页将使用下方的自定义背景图。</template>
    <template v-else>首页将使用内置海岸插画。选择「站点壁纸」可展示自定义背景图。</template>
  </p>
</template>

<style scoped>
.appearance-settings {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.1fr);
  gap: 28px;
}
.choices { display: grid; gap: 16px; }
fieldset, figure { min-width: 0; border: 0; padding: 0; margin: 0; }
legend, figcaption { font-size: 13px; font-weight: 600; color: #334d43; padding: 0; margin-bottom: 7px; }
.options { display: grid; grid-auto-flow: column; grid-auto-columns: minmax(0, 1fr); gap: 6px; }
label { position: relative; }
input {
  position: absolute;
  inset: 0;
  z-index: 1;
  width: 100%;
  height: 100%;
  margin: 0;
  padding: 0;
  opacity: 0;
  cursor: pointer;
}
.option {
  min-height: 42px;
  padding: 5px 2px;
  border: 1px solid #dce5df;
  border-radius: 9px;
  display: flex;
  gap: 5px;
  justify-content: center;
  align-items: center;
  color: #42584b;
  font-size: 13px;
}
.colors .option { flex-direction: column; font-size: 12px; padding-block: 7px; }
.swatch {
  width: 25px;
  height: 25px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--tint);
  color: #fff;
}
input:hover + .option { border-color: #83aa9e; }
input:checked + .option {
  color: #164b3e;
  font-weight: 600;
  background: #edf7f3;
  border-color: #245d50;
  box-shadow: inset 0 0 0 1px #245d50;
}
input:focus-visible + .option { outline: 3px solid #3c72bd; outline-offset: 2px; }
@media (forced-colors: active) {
  .swatch { forced-color-adjust: none; }
  input:checked + .option { border: 2px solid Highlight; }
}
.banner-hint { color: #52665c; font-size: 13px; line-height: 1.7; margin: 16px 0 0; }
.homepage-sample {
  --surface: light-dark(white, #1c2533);
  --accent: light-dark(var(--link), color-mix(in srgb, var(--tint) 50%, white));
  color-scheme: light;
  overflow: hidden;
  overflow-wrap: anywhere;
  text-align: center;
  border: 1px solid #172e431f;
  border-radius: 13px;
  background: light-dark(color-mix(in srgb, var(--tint) 4%, #f6f8fa), #101621);
  color: light-dark(#1d2736, #f1f5fb);
  font-size: 12px;
}
[data-mode='dark'] { color-scheme: dark; }
[data-mode='system'] { color-scheme: light dark; }
.sample-nav, .sample-tabs, .sample-tabs b { display: flex; align-items: center; gap: 6px; }
.sample-nav { padding: 9px 14px; background: var(--surface); }
.sample-nav b { text-overflow: ellipsis; overflow: hidden; white-space: nowrap; margin-right: auto; }
.sample-nav .site-icon, .sample-tabs .site-icon { width: 15px; height: 15px; }
.sample-banner { display: grid; align-content: center; gap: 6px; padding: 22px 10%; }
.sample-banner strong, .sample-banner span {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  text-wrap: balance;
}
.sample-banner strong { font-size: 18px; line-height: 1.4; }
.homepage-sample:not([data-banner='plain']) .sample-banner {
  min-height: 149px;
  color: white;
  text-shadow: 0 1px 5px #052343;
  background:
    linear-gradient(#10275a33, #112e5966),
    var(--artwork, url('/skyline.webp')) center 32% / cover no-repeat,
    #152341;
  background-blend-mode: normal, var(--blend, normal);
}
[data-mode='dark'] .sample-banner { --blend: soft-light; }
@media (prefers-color-scheme: dark) {
  [data-mode='system'] .sample-banner { --blend: soft-light; }
}
.sample-tabs { margin: 10px; background: var(--surface); border-radius: 8px; padding: 6px 10px 6px 6px; }
.sample-tabs b { margin-right: auto; background: var(--accent); color: var(--surface); border-radius: 6px; padding: 5px 10px; }
@container (max-width: 675px) {
  .appearance-settings { grid-template-columns: minmax(0, 1fr); gap: 18px; }
}
@container (max-width: 330px) {
  .options { gap: 4px; }
  .option { font-size: 12px; }
  .option > .site-icon { display: none; }
}
</style>
