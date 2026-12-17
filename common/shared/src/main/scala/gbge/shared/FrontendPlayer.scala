package gbge.shared

import zio.blocks.schema.Schema
import zio.blocks.schema.json.JsonCodec

case class FrontendPlayer(
    id: Int,
    name: String,
    isAdmin: Boolean,
    role: Option[Int] = None,
    isBot: Boolean = false,
    strategyNumber: Option[Int] = None
) {
  def displayName: String = if (isBot) s"$name (bot)" else name
}

object FrontendPlayer {
  val codec: JsonCodec[FrontendPlayer] = Schema.derived.jsonCodec

  def getNameOfPlayerWithRole(
      roleNumber: Int
  )(implicit players: List[Player]): String = {
    players
      .find(_.role.contains(roleNumber))
      .map(_.displayName)
      .getOrElse(MISSING_PLAYERS_NAME)
  }

  val MISSING_PLAYERS_NAME: String = "###MISSING_PLAYER###"
}
