const fs = require("node:fs")
const vm = require("node:vm")
const assert = require("node:assert/strict")
const { DatabaseSync } = require("node:sqlite")
const assets = ".local/offline/assets"
const db = new DatabaseSync(assets + "/content.sqlite", { readOnly: true })
const context = {}
vm.runInNewContext(fs.readFileSync(assets + "/endless.js", "utf8"), context)
const words = []
function add(id, other) {
  const word = JSON.parse(db.prepare("SELECT payload FROM word JOIN sense ON word.number=sense.word WHERE sense.id=?").get(id).payload)
  word.meanings = word.meanings.filter(m => m.id === id)
  const target = other && { wordId: db.prepare("SELECT word.id FROM word JOIN sense ON word.number=sense.word WHERE sense.id=?").get(other).id, senseId: other }
  words.push({ word, target })
}
for (const row of db.prepare("SELECT id FROM sense WHERE example=1 AND level='A1' LIMIT 30").all()) add(row.id)
for (const {id,other} of db.prepare("SELECT id,other FROM synonym LIMIT 6").all()) {
  add(id, other)
  add(other, id)
}
let run
function step(command, input = {}) {
  const data = {run, command, input, id:"offline-test", version:run?.version, words, record:0}
  const result = context.Endless.execute(data)
  assert.equal(result.error, undefined, command)
  run = JSON.parse(JSON.stringify(result.run))
  assert.equal(result.view.version, run.version)
  return result.view
}
let view = step("startSurvival", {mode:"ENDLESS"})
const kinds = new Set()
for (let i = 0; i < 300 && run.wins < 13; i++) {
  if (view.draft) view = step("chooseSurvivalUpgrade", {upgradeId:view.draft.options[0].id})
  else if (run.rest) view = step("chooseSurvivalRest", {choice: view.restRewards.healedHp > run.heroHp ? "HEAL" : view.restRewards.ticketsAfter > run.tokens ? "TOKEN" : "PASS"})
  else if (run.status === "CHECKPOINT") view = step("beginSurvivalEncounter")
  else {
    assert.equal(run.status,"BATTLE")
    view = step("chooseSurvivalAction",{action:"ATTACK",canListen:true})
    const q = run.question
    if (q.kind === "LISTEN") {
      const before = run
      step("fallbackSurvivalListening", {questionId:q.id})
      assert.equal(run.question.kind, "WORD")
      assert.equal(run.question.correctChoice, q.correctChoice)
      run = before
    }
    kinds.add(q.kind)
    if (run.answers === 11) assert.equal(kinds.size,6)
    assert.equal(step("resume").question.id,q.id)
    const turn = run.version
    const answer = {questionId:q.id,choice:q.kind === "SPELLING" ? q.solution : q.correctChoice}
    view = step("answerSurvival",answer)
    assert.equal(view.feedback.correct,true)
    assert.equal(context.Endless.execute({run,command:"answerSurvival",input:answer,id:run.id,version:turn}).error,"CONFLICT")

  }
}
assert.equal(run.wins,13)
console.log("Offline",run.wins,"wins",run.answers,"answers",Array.from(kinds))
for (let i = 0; i < 100 && run.status !== "LOST"; i++) {
  if (view.draft) view = step("chooseSurvivalUpgrade", {upgradeId:view.draft.options[0].id})
  else if (run.status === "CHECKPOINT") view = step("beginSurvivalEncounter")
  else {
    step("chooseSurvivalAction", {action:"ATTACK",canListen:false})
    const q = run.question
    assert.notEqual(q.kind, "LISTEN")
    const choice = q.kind === "SPELLING" ? q.solution.slice(1) + q.solution[0] : (q.correctChoice + 1) % 4
    view = step("answerSurvival", {questionId:q.id, choice})
    assert.equal(view.feedback.correct, false)
  }
}
assert.equal(run.status, "LOST")
assert.equal(run.heroHp, 0)
assert.equal(step("resume").endlessResult.record, run.wins)
assert.equal(run.endlessResult.newRecord, true)
console.log("Offline game over",run.heroHp,"HP, record",run.wins)
db.close()
