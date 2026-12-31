import { readFileSync } from 'node:fs'
const [release] = JSON.parse(readFileSync(new URL('./content/releases.json', import.meta.url), 'utf8'))
export const version = release.version
export function installed(kind) {
  const [, file] = release.downloads.find(([, name]) => name.endsWith('-' + kind + '.apk'))
  const build = file.split('-').at(-2)
  return `${version}（构建 ${build}）`
}
