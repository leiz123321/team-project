# Poker vs. Computer

## Team Information

### Team Members
- Lei Zhang
- Qijian Yang
- Aalim Mohammed
- Agrim Rana

---

## Project Description

### Domain

A desktop application that lets one person play poker against a computer
opponent. Besides playing, the user can change how the computer plays, look
back at hands they have already played, and ask for the chance of winning in
a situation they describe.

The game is heads-up (one human against one computer) No-Limit Texas Hold'em.

---

## User Stories

### User Story 1

As a player, I want to play a game of poker against the computer so that I can
practise without needing other people.

### User Story 2

As a player, I want to change how the computer opponent behaves so that I can
practise against different playing styles.

### User Story 3

As a player, I want to review my previous hands so that I can see how to
improve.

### User Story 4

As a player, I want to input a specific situation and see my chance of winning
so that I can learn which hands are worth playing.

---

## Use Cases

### Use Case 1: Start a new hand

1. The user chooses to start a hand.
2. The system shuffles the deck, posts the blinds, and deals two hole cards to each player.
3. The system shows the user's cards, both players' chips, the pot, and the actions the user may take.
4. If either player has fewer chips than the big blind, the match ends before the next deal.

### Use Case 2: Take a betting action

1. The user chooses to fold, check, call, bet, or raise, giving an amount where one is needed.
2. If the action is not allowed in the current situation, the system tells the user why and nothing changes.
3. Otherwise the system applies the action, and the computer opponent then acts according to its current configuration.
4. When a betting round ends, the system reveals the next community cards.
5. When the hand ends, either by a fold or by a showdown after the last betting round, the system announces the winner, awards the pot, and saves a record of the hand.

### Use Case 3: Configure the computer opponent

1. The user opens the opponent settings and sees the current configuration.
2. The user picks a playing style and adjusts its settings.
3. The system saves the configuration. It applies from the next hand on and is still there after the program is closed and reopened.

### Use Case 4: Review past hands

1. The user opens the history and sees a list of hands already played, each with its date, result, and chips won or lost.
2. The user selects a hand.
3. The system shows that hand's hole cards, community cards, every action in order, and the outcome.
4. If no hands have been played yet, the system says so.

### Use Case 5: Calculate the chance of winning

1. The user enters their own hole cards and between zero and five community cards.
2. If the input is not valid, for example the same card entered twice, the system tells the user.
3. Otherwise the system shows the chances of winning, tying, and losing, based only on the cards the user entered.

---

## Minimal Viable Product (MVP)

All five use cases above form the MVP. Each team member leads the use cases
of one user story.

| Team Member | MVP Use Case |
|-------------|--------------|
| Qijian Yang | Use Case 1: Start a new hand, and Use Case 2: Take a betting action (User Story 1) |
| Lei Zhang | Use Case 3: Configure the computer opponent (User Story 2) |
| Agrim Rana | Use Case 4: Review past hands (User Story 3) |
| Aalim Mohammed | Use Case 5: Calculate the chance of winning (User Story 4) |

---

## Entities

### Card

One playing card, with a rank and a suit. A card also knows where it currently
is: in the deck, in a player's hand, face down among the community cards, or
face up among the community cards.

### Deck

The 52 distinct cards. It can be shuffled and dealt from.

### HoleCards

The two private cards held by one player.

### Board

The five community cards of a hand. They start face down and are turned face
up in three steps: the flop, the turn, and the river.

### HandValue

How strong a five-card poker hand is, so that any two hands can be compared.

### Player

A participant in the game: a name, a chip count, hole cards, and whether they
have folded. A player cannot bet more chips than they have. A player can work
out their chance of winning from the cards they can see: their own hole cards
and the community cards revealed so far.

### Action

One betting decision: fold, check, call, bet, or raise, with an amount for
bet and raise.

### Game

One hand in progress: the deck, the two players, the community cards, the pot,
the current betting round, and whose turn it is. It decides which actions are
allowed, when a betting round ends, and who wins the pot.

### HandRecord

A finished hand as it is kept in the history: the cards, every action in
order, the winner, and the chips won or lost.

### BotProfile

The computer opponent's chosen playing style and its settings.

---

## API Usage

From the main menu, open **OPPONENT** and select **PROVIDER & API KEY** (or press `P` on the opponent
screen). Choose **Anthropic** or **Gemini** and enter that provider's API key in the masked field.
Choose **Use for this session** to keep the key in memory. To reuse it after
restarting, select **Remember on this device** and choose **Save and use key**. The app saves the
key in your operating system's credential store. If saving fails, the key still works for this session.
**Clear session key** and **Forget saved key** apply only to the selected provider.

On the next computer turn, the selected provider receives the opponent's visible cards, legal actions
and playing style. Both providers return a structured poker decision. If a key is missing or the
response is unusable, the built-in strategy plays the turn.
[Anthropic Messages API](https://platform.claude.com/docs/en/api/messages/create) ·
[Gemini generateContent API](https://aistudio.google.com/api-reference/generate-content)

For each provider, the game looks for a session key first, then a remembered key, then a startup key.
At startup, Anthropic reads `ANTHROPIC_API_KEY`. Gemini reads `GOOGLE_API_KEY` first, then
`GEMINI_API_KEY`. To override the model or timeout, set properties such as `gemini.model` and
`gemini.timeout_seconds` in `data/llm.properties`. The `anthropic.` prefix works the same way.
Existing unprefixed `api_key`, `model`, and `timeout_seconds` entries still apply to Anthropic.

---

## Design Diagrams

The architecture, package layout, and dependency rules are described in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

### UML Class Diagram

See the class diagram in
[docs/ARCHITECTURE.md, section 7.2](docs/ARCHITECTURE.md#72-class-diagram-for-one-use-case).

### Sequence Diagrams

See the sequence diagram in
[docs/ARCHITECTURE.md, section 7.3](docs/ARCHITECTURE.md#73-sequence-diagram).

---

## How to Run

Use JDK 11 or later. In IntelliJ IDEA, open `pom.xml` as a Maven project and run `app.Main`
with the project root as the working directory. On macOS or Linux, you can also launch from
the project root with Maven and Java on your path.

```sh
mvn -q compile dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile=target/runtime-classpath.txt && java -cp "target/classes:$(cat target/runtime-classpath.txt)" app.Main
```

Choose a main menu item with the mouse or with the arrow keys and `Enter`.

- **PLAY** deals the first hand automatically. Click an action, or use `F` to fold, `C` to check or call,
  and `B` or `R` to open the wager control. Choose an amount and press `Enter` to confirm.
  **NEXT HAND** keeps the current stacks. **NEW MATCH** starts over when the match ends.
  **MENU** returns to the main menu, and **PLAY** resumes an unfinished hand.
  Completed hands are saved to `data/hand_history.json`.
- **OPPONENT** lets you set the playing style and aggression. **SAVE** writes the profile to
  `data/bot_profile.json` for the next hand.
- **QUIT** closes the window.

Run `mvn test` from the project root to run the test suite.

### Connecting the History and Odds screens

The History (UC4) and Odds (UC5) screens each appear in the menu once their team's use case is supplied.
In `AppBuilder.createApplication()`, register either or both on the existing `OptionalScreens` object.
Each registration takes a factory that receives the screen's presenter and returns its input boundary.

| Screen | Registration | Backend handles requests through | Backend sends results through |
|---|---|---|---|
| History | `withHistory` | `ViewHistoryInputBoundary` | `ViewHistoryOutputBoundary` |
| Odds | `withEquity` | `CalculateEquityInputBoundary` | `CalculateEquityOutputBoundary` |

For example, once the UC5 implementation is available, its constructor can be registered with
`return createApplication(new OptionalScreens().withEquity(CalculateEquityInteractor::new));`.
If a use case needs a data store, capture that store in the factory when constructing the use case.
The existing controllers, presenters, and animated screens handle the rest.

To add a Swing page, register its panel with `screens.addScreen("Page name", panel)`
in `AppBuilder.createApplication`. This adds its menu button and return navigation.
The optional third argument runs each time the page opens. A second frontend can use
the controllers and view models from one `app.PokerSession` to play the same game.

---

## Notes

- Team norms are in [TeamContract.md](TeamContract.md).
