package chat.shared

import gbge.shared.GameState.IN_PROGRESS
import gbge.shared.{Game, GameRole, GameState}

abstract class AbstractChatGame(
    val messages: List[Message]
) extends Game[Speaker, ChatAction] {

  override lazy val state: GameState = IN_PROGRESS

  override val minPlayerNumber: Int = 1
  override val maxPlayerNumber: Int = 6

  override val allPossibleRoles: List[Speaker] =
    List(Speaker(1), Speaker(2), Speaker(3), Speaker(4), Speaker(5), Speaker(6))

  override val activeRoles: List[Speaker] = allPossibleRoles
}
