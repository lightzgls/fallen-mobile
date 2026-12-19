// Plays Survival through the bundled rules with a few made-up words.
// Build first: node tools/offline/build-endless.cjs <backend>
const fs = require("node:fs")
const vm = require("node:vm")
const assert = require("node:assert/strict")

const context = {}
vm.runInNewContext(fs.readFileSync(".local/offline/assets/endless.js", "utf8"), context)
const spellings = ["book", "apple", "river", "music", "brave", "garden", "window", "travel",
  "bread", "doctor", "summer", "pencil", "market", "island", "letter", "kitchen"]
const words = spellings.map((spelling, index) => ({
  word: {
    id: `word-${spelling}`, version: 1, spelling,
    meanings: [{ id: `sense-${spelling}`, text: `Nghĩa ${index}`, example: `We talk about the ${spelling} today.` }],
  },
}))

function play(mode, bossDefeatedBefore) {
  let run = null
  const id = `offline-${mode.toLowerCase()}`
  function step(command, input = {}) {
    const result = context.Endless.execute({ run, command, input, id, version: run?.version, words, record: 0, bossDefeatedBefore })
    assert.equal(result.error, undefined, `${mode} ${command}`)
    run = JSON.parse(JSON.stringify(result.run))
    return result.view
  }
  let view = step("startSurvival", mode === "ENDLESS" ? { mode } : {})
  assert.equal(view.mode, mode === "ENDLESS" ? "ENDLESS" : undefined)
  for (let i = 0; i < 600 && run.status !== "WON" && run.status !== "LOST" && !(mode === "ENDLESS" && run.wins > 12); i++) {
    if (view.draft) view = step("chooseSurvivalUpgrade", { upgradeId: view.draft.options[0].id })
    else if (run.rest) view = step("chooseSurvivalRest", { choice: "HEAL" })
    else if (run.status === "CHECKPOINT") view = step("beginSurvivalEncounter")
    else {
      view = step("chooseSurvivalAction", { action: "ATTACK", canListen: false })
      const q = run.question
      assert.equal(step("resume").question.id, q.id)
      view = step("answerSurvival", { questionId: q.id, choice: q.kind === "SPELLING" ? q.solution : q.correctChoice })
      assert.equal(view.feedback.correct, true)
    }
  }
  return run
}

const journey = play("JOURNEY", false)
assert.equal(journey.status, "WON")
assert.equal(journey.wins, 12)
assert.equal(journey.mode, undefined)
assert.deepEqual(journey.rewards, { firstBossDefeated: true })
assert.equal(journey.endlessResult, undefined)
assert.deepEqual(play("JOURNEY", true).rewards, { firstBossDefeated: false })

const endless = play("ENDLESS", false)
assert.equal(endless.mode, "ENDLESS")
assert.ok(endless.wins > 12, "Endless continues after the Fire Worm")
assert.equal(endless.rewards, undefined)
console.log(`Journey won ${journey.wins}/12 in ${journey.answers} answers; Endless passed ${endless.wins} encounters`)
