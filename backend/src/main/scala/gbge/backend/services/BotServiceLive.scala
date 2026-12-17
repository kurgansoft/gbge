package gbge.backend.services

import gbge.backend.models.Universe
import gbge.shared.actions.Action
import gbge.shared.ai.ActionDispatcher
import zio.stream.{SubscriptionRef, ZPipeline}
import zio.{IO, Ref, Scope, UIO, ZEnvironment, ZIO, ZLayer}

case class BotServiceLive(
    uRef: SubscriptionRef[Universe],
    botMap: Ref[Map[Int, zio.Fiber.Runtime[Nothing, Unit]]],
    started: Ref[Boolean]
) extends BotService {

  private def handleNewUniverse(
      universe: Universe,
      mainService: MainService
  ): ZIO[Scope, Nothing, Unit] =
    for {
      scope <- ZIO.scope
      registeredBots <- botMap.get
      recentlyDeactivatedOrRemovedBotIds: List[Int] =
        registeredBots.keys
          .filter(id => universe.bots.find(_.id == id).forall(!_.live))
          .toList
      _ <- ZIO.foreachDiscard(recentlyDeactivatedOrRemovedBotIds) { id =>
        for {
          _ <- ZIO.log(s"Stopping the loop of bot with id [$id].")
          fiber <- botMap.get.map(_.get(id))
          _ <- ZIO.foreachDiscard(fiber)(_.interrupt.unit)
          _ <- botMap.update(_ - id)
        } yield ()
      }
      newlyActivatedBots = universe.bots.filter(bot =>
        bot.live && !registeredBots.contains(bot.id)
      )
      _ <- ZIO.when(newlyActivatedBots.nonEmpty)(for {
        _ <- ZIO.foreachDiscard(newlyActivatedBots)(bot =>
          for {
            _ <- ZIO.log(s"Starting the loop of bot with id [${bot.id}].")
            dispatcher = new ActionDispatcher {
              override def dispatchAction(action: Action): IO[Unit, Unit] =
                for {
                  _ <- mainService
                    .handleAction(action, bot.id)
                    .tapError(e =>
                      ZIO.logError(s"Failed to execute action [$action]")
                    )
                    .either
                } yield ()
            }
            fuSr <- SubscriptionRef.make(
              universe.getFrontendUniverseForPlayer(Some(bot.id))
            )
            _ <- (uRef.changes
              .map(
                _.getFrontendUniverseForPlayer(Some(bot.id))
              ) >>> ZPipeline.changes)
              .foreach(fuSr.set)
              .forkIn(scope)
            sg = universe.supportedGames(universe.selectedGame.get)
            botStrategy = sg.botStrategies(bot.strategyNumber.get)
            fiberRuntime <- botStrategy
              .loop(bot.id, fuSr)
              .provideEnvironment(ZEnvironment(dispatcher))
              .forkIn(scope)
            _ <- botMap.update(map => map.updated(bot.id, fiberRuntime))
          } yield ()
        )
      } yield ())

    } yield ()

  override def startWithMainService(
      mainService: MainService
  ): UIO[Unit] = ZIO.scoped {
    for {
      _ <- started.set(true)
      _ <- ZIO.log("Bot service started!")
      _ <- uRef.changes.foreach(u => handleNewUniverse(u, mainService))
      _ <- ZIO.never
    } yield ()
  }
}

object BotServiceLive {
  val layer: ZLayer[SubscriptionRef[Universe], Nothing, BotService] = ZLayer {
    for {
      uRef <- ZIO.service[SubscriptionRef[Universe]]
      botMapRef <- Ref.make(Map.empty[Int, zio.Fiber.Runtime[Nothing, Unit]])
      started <- Ref.make(false)
    } yield BotServiceLive(uRef, botMapRef, started)
  }
}
