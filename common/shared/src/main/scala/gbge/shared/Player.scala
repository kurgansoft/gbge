package gbge.shared

import zio.blocks.schema.Schema
import zio.blocks.schema.json.JsonCodec

sealed trait Player {
  val id: Int
  val name: String
  val isAdmin: Boolean
  val role: Option[Int]
  val isBot: Boolean

  lazy val displayName: String = if (isBot) s"$name (bot)" else name
}

object Player {
  val codec: JsonCodec[Player] = Schema.derived.jsonCodec
}

case class HumanPlayer(
    id: Int,
    name: String,
    isAdmin: Boolean = false,
    role: Option[Int] = None
) extends Player {
  override val isBot: Boolean = false
}

case class Bot(
    id: Int,
    name: String,
    role: Option[Int] = None,
    strategyNumber: Option[Int] = None,
    live: Boolean = false
) extends Player {
  override val isAdmin: Boolean = false
  override val isBot: Boolean = true

  val canBeLaunched: Boolean = strategyNumber.nonEmpty && role.nonEmpty && !live

}

object Bot {
  val names: Set[String] = Set(
    "Unit-07",
    "NPC-4412",
    "Byte",
    "Servo",
    "Beepboop",
    "Cogsworth.exe",
    "Proc_Daemon",
    "Autonomaton",
    "R0B-0T",
    "Sparky.bot",
    "Glitchy",
    "Ctrl-Alt-Dave"
  )
}
