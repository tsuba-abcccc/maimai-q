import { readFileSync } from 'node:fs'
export const ICONS = new Function(`return ${readFileSync(new URL('../public-site/src/queue/OperationIcon.vue', import.meta.url), 'utf8').match(/const ICONS = (\{[\s\S]*?\n\})/)[1]}`)()
export const icon = (name, size = 26) => {
  const i = ICONS[name]
  if (!i) throw new Error(`no icon ${name}`)
  const rect = ([x, y, w, h, r], extra = '') => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}"${extra}/>`
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${
    (i.faintRects || []).map((r) => rect(r, ' opacity=".45"')).join('')}${(i.rects || []).map((r) => rect(r)).join('')}${
    (i.circles || []).map(([x, y, r]) => `<circle cx="${x}" cy="${y}" r="${r}"/>`).join('')}${(i.paths || []).map((d) => `<path d="${d}"/>`).join('')}</svg>`
}
