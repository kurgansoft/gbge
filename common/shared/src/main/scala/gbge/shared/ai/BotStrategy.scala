package gbge.shared.ai

import gbge.shared.{FrontendGame, FrontendUniverse}
import zio.ZIO
import zio.stream.SubscriptionRef

trait BotStrategy[FG <: FrontendGame[?, ?]] {
  val name: String
  val description: String
  def loop(
      id: Int,
      r: SubscriptionRef[FrontendUniverse]
  ): ZIO[ActionDispatcher, Nothing, Unit]
}
