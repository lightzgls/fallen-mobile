# Dictionary and learning flows

What the learner can rely on. Where the code lives is in [architecture.md](architecture.md).

Everything below runs on the device, for guests and accounts alike, and works without a network. The UI follows
Figma `VrMB9EvgkVSZJNxe2pqLXz`, Android UX v2 page `174:4379`.

## Looking words up

- Search takes English or Vietnamese, with or without tone marks. When nothing matches, close spellings are
  suggested; when there are none, the screen says the word was not found. It is never an error.
- A word's page shows synonyms, antonyms and word family only when it has them. Tapping one opens that word, and
  Back returns to the word before it.
- Opening a word records it in the lookup history: the latest 30 distinct words per owner. Searches that were
  not opened do not enter it.
- Quick lookup takes selected or shared text through `ACTION_PROCESS_TEXT` and `ACTION_SEND`. It needs no overlay
  permission.

## Studying

- Topics, published decks, saved words and the suggested session share one session screen. A session pins the
  words it started with.
- A card has to be revealed before it is rated. Only a stored rating moves on. A word not remembered is saved; one
  remembered is not.
- Cards flip around the vertical axis. After that, drag left for not remembered or right for remembered. A short
  drag returns. Buttons do the same.
- Review intervals are 1, 3, 7, 14 and 30 calendar days in Vietnam time. A new word starts at level 1, due
  tomorrow. Remembering raises the level, forgetting lowers it, between 1 and 5. Removing a word drops its plan;
  saving it again starts a new one, so an open session cannot rate the old one.
- Published decks are downloaded once and studied here afterwards. The 14 topics need no download.

## Games

- Match and Listen take their words from saved words, any topic at the learner's level, or a downloaded deck. A
  source with too few words says how many it needs.
- Survival (Journey and Endless) keeps one run per mode and owner and continues where it stopped.

## Speech

Playback uses installed English UK or US voices and stops on navigation, a new card or a change of owner. A missing
voice is reported and does not affect the result. Auto-read is off by default and applies to new flashcards, not to
reviews.

## Owners

A signed-out learner is the owner `guest`, an account is its Firebase UID and the sample mode is `demo`. Their
records never mix, except that signing in hands the guest's over to the account; see
[Sync](architecture.md#sync).
