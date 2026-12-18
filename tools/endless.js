import * as journey from "./survival-v4-journey"
import { chooseSurvivalV4Action, issueSurvivalV4Question } from "./survival-v4-combat"
import { nextSurvivalV4Question, questionOrder, survivalV4SenseKey } from "./survival-v4-questions"

function ask(run, input, items) {
  const turn = chooseSurvivalV4Action(run.turn, input.action)
  const words = items.map(({ word }) => ({
    wordId: word.id, wordVersion: word.version, word,
    entry: { focusMeaningId: word.meanings[0].id }
  }))
  const speech = new Map()
  const synonyms = new Map()
  for (const { word, target } of items) {
    if (input.canListen) speech.set(word.id, word.spelling)
    if (target) {
      const key = survivalV4SenseKey({ wordId: word.id, senseId: word.meanings[0].id })
      synonyms.set(key, [survivalV4SenseKey(target)])
    }
  }
  const order = questionOrder(run.seed, run.answers, run.wins, run.questionBag)
  const question = nextSurvivalV4Question(
    { words, synonyms, speech }, run.seed, run.answers, run.wins,
    run.recent, run.misses, run.mode === "ENDLESS", order
  )
  return { ...run, question, turn: issueSurvivalV4Question(turn, question.id), feedback: null, openingUltimate: undefined }
}

function advance(run, command, input, words) {
  switch (command) {
    case "beginSurvivalV4Encounter": return journey.beginSurvivalV4Encounter(run)
    case "chooseSurvivalV4Upgrade": return journey.chooseSurvivalV4Upgrade(run, input.upgradeId)
    case "rerollSurvivalV4Draft": return journey.rerollSurvivalV4Draft(run)
    case "chooseSurvivalV4Rest": return journey.chooseSurvivalV4Rest(run, input.choice)
    case "chooseSurvivalV4Action": return ask(run, input, words)
    case "answerSurvivalV4": return journey.answerSurvivalV4Run(run, input.questionId, input.choice)
    case "fallbackSurvivalV4Listening": {
      const q = run.question
      if (q.kind !== "LISTEN" || q.id !== input.questionId) throw Error("CONFLICT")
      return { ...run, question: { ...q, kind: "WORD", prompt: q.meaning, audioText: undefined } }
    }
    default: throw Error("CONFLICT")
  }
}

// Runs one Survival V4 command on the device. Journey and Endless use the same
// rules as the server; the caller keeps one saved run per mode.
export function execute({ run, command, input, id, version, words, record, bossDefeatedBefore }) {
  try {
    if (command === "startSurvivalV4") {
      const mode = input?.mode === "ENDLESS" ? "ENDLESS" : "JOURNEY"
      run = journey.newSurvivalV4Run(id, id, run?.misses, mode)
    } else if (command !== "resume") {
      if (run.id !== id || run.version !== version) throw Error("CONFLICT")
      run = advance(run, command, input, words)
      run.version++
      if (run.status === "LOST" && run.mode === "ENDLESS") {
        run.endlessResult = { record: Math.max(record, run.wins), newRecord: run.wins > record }
      }
      if (run.status === "WON" && !run.rewards) {
        run.rewards = { firstBossDefeated: !bossDefeatedBefore }
      }
    }
    return { run, view: journey.survivalV4View(run) }
  } catch (error) {
    return { error: error.message }
  }
}
