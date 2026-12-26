// Read-only release review. Run from the repository root.
import { readFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
const read = file => readFileSync(file, 'utf8')
const inbox = read('docs/Release-inbox.md')
const board = read('docs/Release.md')
const gates = [...board.matchAll(/^\| ([A-Z]+) \| (.*?) \|/gm)]
const ids = new Set(gates.map(m => m[1]))
const records = new Map()
const errors = []
const open = []
const proof = []
for (const line of inbox.split(/\r?\n/).filter(x => x.startsWith('| [#'))) {
  const [, ref, kind, state, gate, , evidence] = line.split('|').map(x => x.trim())
  const number = Number(ref.match(/#(\d+)/)?.[1])
  if (!number || records.has(number) || !ids.has(gate) || !ref.endsWith('/'+number+')')) errors.push(ref)
  records.set(number, {kind,state})
  if (/^Included .+/.test(evidence ?? '')) proof.push(number)
  else if (!/^(Verified|Deferred|Excluded) .+/.test(evidence ?? '')) open.push(number)
}
if (!records.size || !ids.size || ids.size !== gates.length) errors.push('Invalid tracker structure')
if (process.argv.includes('--github')) {
  const live = new Set()
  for (const [kind,command] of [['Issue','issue'],['PR','pr']]) {
    const items = JSON.parse(execFileSync('gh',[command,'list','-R','arnav-kr/Bluke','--state','all','--limit','1000','--json','number,state'],{encoding:'utf8'}))
    if (items.length >= 1000) errors.push('List limit reached. Paginate before release.')
    for (const item of items) {
      live.add(item.number)
      const saved = records.get(item.number)
      if (!saved || saved.kind !== kind || saved.state !== item.state.toLowerCase())
        errors.push('#'+item.number+' '+kind+' '+item.state)
    }
  }
  for (const id of records.keys()) if (!live.has(id)) errors.push('Missing upstream #'+id)
}
const pending = gates.filter(m => m[2] !== 'Verified').map(m => m[1])
console.log(records.size,'GitHub records,',open.length,'decisions outstanding')
console.log(proof.length,'included items awaiting proof',proof.join(', '))
console.log('Pending gates',pending.join(', ') || 'none')
if (errors.length) console.error(errors)
if (errors.length || (process.argv.includes('--strict') && (pending.length || open.length || proof.length))) process.exitCode=1
