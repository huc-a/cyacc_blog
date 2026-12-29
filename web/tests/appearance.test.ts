import { expect, it } from 'vitest'
import { appearanceOverrides, normalizeAppearance, resolveAppearance } from '../app/utils/appearance'

it('reads legacy settings without mutating them', () => {
  expect(normalizeAppearance({ background: 'mist' })).toEqual({ banner: 'coast', color: 'sky', mode: 'light' })
  expect(normalizeAppearance({ background: 'blue' }).banner).toBe('wallpaper')
  expect(normalizeAppearance({ background: 'dusk' }).banner).toBe('plain')
})

it('only overrides the options actually chosen by a visitor', () => {
  const site = {
    background: 'mist', backgroundAssetId: 7,
    appearance: { banner: 'wallpaper', color: 'rose', mode: 'system' }
  } as const
  expect(resolveAppearance(site, { color: 'mint' })).toEqual({ banner: 'wallpaper', color: 'mint', mode: 'system' })
  expect(resolveAppearance(site, null)).toEqual(site.appearance)
  expect(resolveAppearance({ ...site, backgroundAssetId: null }, null).banner).toBe('coast')
  expect(site.appearance.banner).toBe('wallpaper')
})

it('discards stale and malformed cookie options without losing valid ones', () => {
  for (const value of [false, null, [], 'invalid', { banner: 'bad', mode: 'auto', color: 'navy' }])
    expect(appearanceOverrides(value)).toEqual({})
  expect(appearanceOverrides({ banner: 'plain', mode: {}, ignored: 1 })).toEqual({ banner: 'plain' })
})
