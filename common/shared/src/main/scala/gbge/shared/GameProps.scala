package gbge.shared

import gbge.shared.actions.GameAction
import gbge.shared.ai.BotStrategy
import sttp.client4.{Request, UriContext, basicRequest}
import zio.blocks.schema.json.JsonCodec

trait GameProps[GR <: GameRole, GA <: GameAction, FG <: FrontendGame[GR, GA]] {
  val name: String
  val urlFragment: String

  val actionCodec: JsonCodec[GA]
  val gameCodec: JsonCodec[FG]

  val botStrategies: Map[Int, BotStrategy[FG]]

  def createSttpRequestFromGameAction(
      gameAction: GameAction
  ): Option[Request[Either[String, String]]] = {
    val castedGameAction: GA = gameAction.asInstanceOf[GA]
    Some(
      basicRequest
        .post(uri"performAction/$urlFragment/")
        .body(actionCodec.encodeToString(castedGameAction))
    )
  }
}
