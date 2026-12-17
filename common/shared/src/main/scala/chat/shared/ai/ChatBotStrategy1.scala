package chat.shared.ai

import chat.shared.{ClientChatGame, SendMessage}
import gbge.shared.FrontendUniverse
import gbge.shared.ai.{ActionDispatcher, BotStrategy}
import zio.{ZIO, ZIOAspect, durationInt}
import zio.stream.SubscriptionRef

case object ChatBotStrategy1 extends BotStrategy[ClientChatGame] {
  override val name: String = "s1"
  override val description: String = "simple chat strategy"

  override def loop(
      id: Int,
      r: SubscriptionRef[FrontendUniverse]
  ): ZIO[ActionDispatcher, Nothing, Unit] = (for {
    _ <- ZIO.log("starting bot loop")
    actionDispatcher <- ZIO.service[ActionDispatcher]
    _ <- r.changes.foreach(fu =>
      for {
        _ <- ZIO.log(s"ne fu arrived: $fu")
        _ <- ZIO.sleep(5.seconds)
        _ <- actionDispatcher.dispatchAction(SendMessage("???")).either
      } yield ()
    )
    _ <- ZIO.never
  } yield ()) @@ ZIOAspect.annotated("botId", s"$id")
}
