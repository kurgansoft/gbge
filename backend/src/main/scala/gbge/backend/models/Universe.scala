package gbge.backend.models

import gbge.backend.*
import gbge.backend.models.Universe.MAX_PLAYER_NUMBER
import gbge.backend.services.{BotService, TokenGenerator}
import gbge.shared.actions.*
import gbge.shared.{
  AbstractUniverse,
  Bot,
  FrontendGame,
  FrontendUniverse,
  HumanPlayer,
  Player
}
import zio.{IO, ZIO}

import scala.language.implicitConversions

type Token = String

case class Universe(
    supportedGames: Seq[BackendGameProps[?, ?, ?]],
    selectedGame: Option[Int] = None,
    game: Option[BackendGame[?, ?, ?]] = None,
    humanPlayers: Map[Token, HumanPlayer] = Map.empty,
    bots: List[Bot] = List.empty,
    candidate: Option[HumanPlayer] = None,
    nextPlayerId: Int = 1
) extends AbstractUniverse {

  override val playersAndBots: List[Player] =
    (humanPlayers.values ++ bots).toList
      .sortBy(_.id)

  val totalNoOfPlayers: Int = playersAndBots.size

  implicit def conversion1(
      universe: Universe
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] =
    Right(universe, ZIO.none)

  implicit def conversion2(
      failure: Failure
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = Left(failure)

  def reduce(action: Action, playerId: Option[Int] = None): Either[
    Failure,
    (Universe, ZIO[TokenGenerator & BotService, Nothing, Option[Action]])
  ] = {
    val player: Option[Player] = playerId.flatMap(id => getPlayerFromId(id))
    action match {
      case Join(name)          => reduceJoin(name)
      case ProvideToken(token) =>
        addTokenToCandidate(token)
      case linkRoleToPlayer: LinkRoleToPlayer =>
        reduceLinkRoleToPlayer(linkRoleToPlayer, player.get)
      case unlinkPlayerFromRole: UnlinkPlayerFromRole =>
        reduceUnlinkPlayerFromRole(unlinkPlayerFromRole, player.get)
      case UnassignRole(role)       => reduceUnassignRole(role)
      case NaturalLink(roles)       => reduceNaturalLink(roles)
      case KickPlayer(playerId)     => reduceKickPlayer(playerId, player.get)
      case adminAction: AdminAction =>
        reduceAdminAction(adminAction, player.get)
      case ga: GameAction => reduceGameAction(ga, player.get)
      case _              => ???
    }
  }

  private def reduceJoin(name: String): Either[
    Failure,
    (Universe, ZIO[TokenGenerator, Nothing, Option[Action]])
  ] = {
    candidate match
      case Some(_) => Left(GeneralFailure("join is already in progress"))
      case None    =>
        if (humanPlayers.isEmpty)
          Right(
            (
              this.copy(candidate =
                Some(HumanPlayer(nextPlayerId, name, isAdmin = true))
              ),
              ZIO
                .serviceWithZIO[TokenGenerator](_.generateToken)
                .map(token => Some(ProvideToken(token)))
            )
          )
        else if (totalNoOfPlayers < Universe.MAX_PLAYER_NUMBER) {
          if (humanPlayers.exists(_._2.name.equalsIgnoreCase(name)))
            Left(
              GeneralFailure("A player with a similar name has already joined.")
            )
          else {
            Right(
              (
                this.copy(candidate = Some(HumanPlayer(nextPlayerId, name))),
                ZIO
                  .serviceWithZIO[TokenGenerator](_.generateToken)
                  .map(token => Some(ProvideToken(token)))
              )
            )
          }
        } else
          Left(
            GeneralFailure("The room is already full.")
          )
  }

  // unsafe; invariant must be maintained by the caller
  private def addTokenToCandidate(token: String): Universe = {
    this.candidate match
      case None    => throw new RuntimeException("should never happen")
      case Some(c) =>
        this.copy(
          candidate = None,
          humanPlayers = humanPlayers + (token -> c),
          nextPlayerId = nextPlayerId + 1
        )
  }

  private def getPlayerFromId(id: Int): Option[Player] = {
    humanPlayers.values.find(_.id == id).orElse(bots.find(_.id == id))
  }

  @unchecked
  private def reduceKickPlayer(
      playerId: Int,
      player: Player
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    if (player.isAdmin || player.id == playerId) {
      val invoker: Option[(String, Player)] =
        humanPlayers.find(pair => pair._2.id == playerId)
      invoker match {
        case Some((tokenOfPlayerToKick, player)) if !player.isAdmin =>
          this.copy(humanPlayers = humanPlayers - tokenOfPlayerToKick)
        case Some((tokenOfPlayerToKick, player)) if player.isAdmin =>
          val temp =
            this.copy(humanPlayers = humanPlayers - tokenOfPlayerToKick)
          if (temp.humanPlayers.isEmpty) temp
          else
            val newAdmin = temp.humanPlayers.minBy(_._2.id)
            temp.copy(humanPlayers =
              temp.humanPlayers.updatedWith(newAdmin._1)({
                case Some(player) => Some(player.copy(isAdmin = true))
                case None         => None
              })
            )
        case None if bots.exists(_.id == playerId) =>
          this.copy(bots = bots.filterNot(_.id == playerId))
        case None => GeneralFailure(s"no player with id [$playerId]")
      }
    } else {
      UnauthorizedFailure("You have no permission to do that.")
    }
  }

  private def reduceAdminAction(
      adminAction: AdminAction,
      player: Player
  ): Either[
    Failure,
    (Universe, ZIO[TokenGenerator & BotService, Nothing, Option[Action]])
  ] = {
    if (!player.isAdmin) {
      UnauthorizedFailure(
        "Only an admin can execute admin actions - which you are not."
      )
    } else {
      adminAction match {
        case SelectGame(gameNumber)               => reduceSelect(gameNumber)
        case UnselectGame                         => reduceUnselectGame()
        case CancelGame                           => reduceCancel()
        case Start                                => reduceStart(player)
        case AddBot                               => reduceAddBot()
        case AddStrategyToBot(id, strategyNumber) =>
          reduceAddStrategyToBot(id, strategyNumber)
        case RemoveStrategyFromBot(id) => reduceRemoveStrategyFromBot(id)
        case LaunchBot(id)             => reduceLaunchBot(id)
        case DelegateAdminRole(idOfTheNewAdmin) =>
          if (
            humanPlayers.values
              .find(_.isAdmin)
              .map(_.id)
              .contains(idOfTheNewAdmin)
          ) {
            GeneralFailure(
              "You cannot delegate the admin role to yourself, since you are the admin already."
            )
          } else if (!humanPlayers.exists(_._2.id == idOfTheNewAdmin)) {
            GeneralFailure(s"There is no player with id #$idOfTheNewAdmin.")
          } else {
            this.copy(humanPlayers = humanPlayers.map(player => {
              if (player._2.isAdmin) {
                val p = player._2
                val p2 = p.copy(isAdmin = false)
                player.copy(_2 = p2)
              } else if (player._2.id == idOfTheNewAdmin) {
                val p = player._2
                val p2 = p.copy(isAdmin = true)
                player.copy(_2 = p2)
              } else {
                player
              }
            }))
          }
        case IncreaseProposedNumberOfPlayers |
            DecreaseProposedNumberOfPlayers =>
          if (game.isEmpty)
            GeneralFailure("There is no game.")
          else {
            val theGame = game.get
            val gameResult = adminAction match {
              case IncreaseProposedNumberOfPlayers =>
                theGame.increaseRoomSize()
              case DecreaseProposedNumberOfPlayers =>
                theGame.decreaseRoomSize()
              case _ => ??? // This can never happen
            }
            gameResult match
              case Left(failure)                => failure
              case Right((reducedGame, effect)) =>
                Right(this.copy(game = Some(reducedGame)), effect)
          }
      }
    }
  }

  private def reduceGameAction(
      ga: GameAction,
      invokingPlayer: Player
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    if (game.isDefined) {
      val theGame = game.get
      val reduceResult = theGame.reduce(ga, invokingPlayer)
      reduceResult match
        case Left(error)                  => Left(error)
        case Right((reducedGame, effect)) =>
          Right(this.copy(game = Some(reducedGame)), effect)
    } else {
      GeneralFailure("no game is defined")
    }
  }

  private def reduceUnassignRole(
      role: Int
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    this.copy(
      humanPlayers = humanPlayers.map(p =>
        p._1 -> p._2.copy(role =
          if (p._2.role.contains(role)) None else p._2.role
        )
      ),
      bots = bots.map(bot =>
        bot.copy(role = if (bot.role.contains(role)) None else bot.role)
      )
    )

  }

  private def reduceSelect(
      gameNumber: Int
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    if (game.isEmpty)
      if (gameNumber >= 0 && gameNumber < supportedGames.size) {
        this.copy(
          selectedGame = Some(gameNumber),
          bots =
            if (selectedGame.contains(gameNumber)) bots
            else bots.map(_.copy(strategyNumber = None))
        )
      } else {
        FAIL
      }
    else
      FAIL
  }

  private def reduceAddBot()
      : Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    lazy val remainingNames: Set[String] = Bot.names -- bots.map(_.name).toSet
    if (totalNoOfPlayers < MAX_PLAYER_NUMBER) {
      val theBot = Bot(nextPlayerId, remainingNames.head)
      this.copy(nextPlayerId = nextPlayerId + 1, bots = bots.appended(theBot))
    } else
      GeneralFailure("full house")
  }

  private def reduceAddStrategyToBot(
      id: Int,
      strategyNumber: Int
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    bots.find(_.id == id) match {
      case None      => GeneralFailure(s"No bot with id [$id].")
      case Some(bot) =>
        selectedGame match {
          case None => GeneralFailure("No game is selected.")
          case Some(gameNumber)
              if gameNumber < 0 || gameNumber >= supportedGames.size =>
            GeneralFailure(s"No supported game with id [$gameNumber].")
          case Some(gameNumber) =>
            supportedGames(gameNumber).botStrategies.get(strategyNumber) match {
              case None =>
                GeneralFailure(
                  s"No bot strategy with id [$strategyNumber] is available for the selected game."
                )
              case Some(strategy) =>
                this.copy(
                  bots = bots.map(currentBot =>
                    if (currentBot.id == bot.id)
                      currentBot.copy(
                        strategyNumber = Some(strategyNumber)
                      )
                    else currentBot
                  )
                )
            }
        }
    }
  }

  private def reduceRemoveStrategyFromBot(
      id: Int
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    bots.find(_.id == id) match {
      case None    => GeneralFailure(s"No bot with id [$id].")
      case Some(_) =>
        this.copy(
          bots = bots.map(bot =>
            if (bot.id == id)
              bot.copy(strategyNumber = None)
            else bot
          )
        )
    }
  }

//  private def registerBotEffect(
//      bot: Bot
//  ): ZIO[BotService, Nothing, Option[Action]] = for {
//    botService <- ZIO.service[BotService]
//    strategyNumber: Int = bot.strategyNumber.get
//    strategyMap: Map[Int, BotStrategy[?]] = supportedGames(
//      selectedGame.get
//    ).botStrategies
//    strategy = strategyMap(strategyNumber)
//    _ <- ZIO.log(s"registering bot effect for bot with id [${bot.id}]")
//    _ <- botService.addBotToLoop(bot.id, strategy).either
//  } yield None

  private def reduceLaunchBot(
      id: Int
  ): Either[Failure, (Universe, ZIO[BotService, Nothing, Option[Action]])] = {
    bots.find(_.id == id) match {
      case None => GeneralFailure(s"No bot with id [$id].")
      case Some(bot) if bot.role.isEmpty =>
        GeneralFailure(s"Bot with id [$id] has no role.")
      case Some(bot) if bot.strategyNumber.isEmpty =>
        GeneralFailure(s"Bot with id [$id] has no strategy.")
      case Some(_) =>
        val updatedBot = bots.find(_.id == id).get.copy(live = true)
        this.copy(bots = bots.map(bot => if (bot.id == id) updatedBot else bot))
    }
  }

  private def reduceStart(player: Player): Either[
    Failure,
    (Universe, ZIO[TokenGenerator & BotService, Nothing, Option[Action]])
  ] = {
    if (
      game.isEmpty && selectedGame.isDefined && selectedGame.get < supportedGames.size
    ) {
      val result = supportedGames(selectedGame.get).start(totalNoOfPlayers)
      val temp = this.copy(game = Some(result._1))
      if (result._2.isDefined) {
        temp.reduce(result._2.get, Some(player.id))
      } else {
        temp
      }
    } else
      FAIL
  }

  private def reduceCancel()
      : Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    if (game.isEmpty)
      FAIL
    else
      this.copy(
        selectedGame = None,
        game = None,
        humanPlayers = humanPlayers.map(pair =>
          pair.copy(
            _2 = pair._2.copy(role = None)
          )
        ),
        bots = bots.map(
          _.copy(role = None, strategyNumber = None)
        )
      )
  }

  private def reduceUnselectGame()
      : Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    if (game.isDefined || selectedGame.isEmpty)
      FAIL
    else
      this.copy(
        selectedGame = None,
        bots = bots.map(
          _.copy(strategyNumber = None)
        )
      )
  }

  private def reduceLinkRoleToPlayer(
      linkRoleToPlayer: LinkRoleToPlayer,
      player: Player
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    def executeLinking(
        gameToModify: BackendGame[?, ?, ?]
    ): Either[Failure, Universe] = {
      val playerId = linkRoleToPlayer.playerId
      val role = linkRoleToPlayer.role
      val humanTarget = humanPlayers.find(pair => pair._2.id == playerId)
      val botTarget = bots.find(_.id == playerId)

      if (humanTarget.isEmpty && botTarget.isEmpty) {
        Left(GeneralFailure("No player with such id."))
      } else if (botTarget.nonEmpty && botTarget.get.strategyNumber.isEmpty) {
        Left(
          GeneralFailure(
            "Cannot add a role to this bot, because it does not have a strategy."
          )
        )
      } else {
        val targetRole =
          humanTarget.flatMap(_._2.role).orElse(botTarget.flatMap(_.role))
        val gameWithoutPreviousRole = targetRole match {
          case Some(previousRole) =>
            gameToModify.unRegisterRoleByIdIfNeeded(previousRole)
          case None => gameToModify
        }
        val isRoleAlreadyTaken: Boolean = humanPlayers.values.exists(player =>
          player.id != playerId && player.role.contains(role)
        ) || bots.exists(participant =>
          participant.id != playerId && participant.role.contains(role)
        )
        if (isRoleAlreadyTaken) {
          Left(GeneralFailure("Role [" + role + "] is already taken."))
        } else {
          gameWithoutPreviousRole.registerRoleById(role).map { modifiedGame =>
            this.copy(
              humanPlayers = humanTarget match {
                case Some((token, target)) =>
                  humanPlayers.updated(token, target.copy(role = Some(role)))
                case None => humanPlayers
              },
              bots = botTarget match {
                case Some(target) =>
                  bots.map(participant =>
                    if (participant.id == playerId)
                      participant.copy(role = Some(role))
                    else participant
                  )
                case None => bots
              },
              game = Some(modifiedGame)
            )
          }
        }
      }
    }

    val isAdmin = player.isAdmin
    val selfLinking = player.id == linkRoleToPlayer.playerId
    if (isAdmin || selfLinking) {
      if (game.isEmpty) {
        GeneralFailure("Cannot link while there is no game...")
      } else {
        val backendGame = game.get
        val gameRoleMaybe =
          backendGame.allPossibleRoles.find(_.roleId == linkRoleToPlayer.role)

        gameRoleMaybe match {
          case None =>
            GeneralFailure(
              s"Role with id [${linkRoleToPlayer.role}] does not exist."
            )
          case Some(role) =>
            executeLinking(backendGame).map(u => (u, ZIO.none))
        }
      }
    } else {
      Left(UnauthorizedFailure("Not entitled to do that."))
    }
  }

  private def reduceUnlinkPlayerFromRole(
      unlinkPlayerFromRole: UnlinkPlayerFromRole,
      player: Player
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    val isAdmin = player.isAdmin
    val selfLinking = player.id == unlinkPlayerFromRole.playerId
    if (isAdmin || selfLinking) {
      if (game.isEmpty) {
        GeneralFailure("Cannot unlink while there is no game...")
      } else {
        val playerId = unlinkPlayerFromRole.playerId
        val target = humanPlayers.values
          .find(_.id == playerId)
          .orElse(
            bots.find(_.id == playerId)
          )
        val theGame = game.get

        if (target.isEmpty) {
          GeneralFailure("No player with such id.")
        } else {
          val targetHasNoRole: Boolean = target.get.role.isEmpty
          if (targetHasNoRole) {
            GeneralFailure("Player has no role to revoke.")
          } else {
            this.copy(
              humanPlayers = humanPlayers.map { case (token, participant) =>
                if (participant.id == playerId)
                  token -> participant.copy(role = None)
                else token -> participant
              },
              bots = bots.map(participant =>
                if (participant.id == playerId)
                  participant.copy(role = None)
                else participant
              ),
              game =
                Some(theGame.unRegisterRoleByIdIfNeeded(target.get.role.get))
            )
          }
        }
      }
    } else {
      UnauthorizedFailure("Not entitled to do that.")
    }
  }

  private def reduceNaturalLink(
      roles: List[Int]
  ): Either[Failure, (Universe, IO[Nothing, Option[Action]])] = {
    val allPlayers = (humanPlayers.values.toList ++ bots).sortBy(_.id)
    val updatedIds = allPlayers.zipWithIndex.collect {
      case (participant, index) if index < roles.size =>
        participant.id -> roles(index)
    }.toMap

    this.copy(
      humanPlayers = humanPlayers.map { case (token, participant) =>
        token -> participant.copy(role =
          updatedIds.get(participant.id).orElse(participant.role)
        )
      },
      bots = bots.map(participant =>
        participant.copy(role =
          updatedIds.get(participant.id).orElse(participant.role)
        )
      )
    )
  }

  def getFrontendUniverseForPlayer(
      playerId: Option[Int] = None
  ): FrontendUniverse = {
    val role: Option[Int] =
      playerId
        .flatMap(pi => humanPlayers.find(_._2.id == pi))
        .flatMap(_._2.role)
    FrontendUniverse(
      selectedGame,
      game.map[FrontendGame[?, ?]](_.toFrontendGame(role)),
      playersAndBots
    )
  }

}

object Universe {
  val MAX_PLAYER_NUMBER: Int = 12
}
