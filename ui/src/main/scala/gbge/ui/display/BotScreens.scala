package gbge.ui.display

import gbge.client.events_and_effects.{
  CHANGE_TO_TAB,
  DispatchActionWithToken,
  GeneralEvent,
  PlayerEvent
}
import gbge.shared.actions.*
import gbge.shared.ai.BotStrategy
import gbge.shared.{Bot, FrontendUniverse, GameRole}
import gbge.ui.eps.player.ClientState
import japgolly.scalajs.react.*
import japgolly.scalajs.react.ReactEventFrom
import japgolly.scalajs.react.vdom.TagOf
import japgolly.scalajs.react.vdom.all.*
import org.scalajs.dom.HTMLSelectElement
import org.scalajs.dom.html.Div
import uiglue.EventLoop

object BotScreens {

  def botScreen(
      state: ClientState,
      eventHandler: EventLoop.EventHandler[GeneralEvent | PlayerEvent]
  ): TagOf[Div] = {
    val frontendUniverse = state.frontendUniverse.get
    val bots =
      frontendUniverse.playersAndBots.filter(_.isBot).asInstanceOf[List[Bot]]
    val availableRoles: List[GameRole] =
      frontendUniverse.availableRoles.sortBy(_.roleId)

    val botStrategies: Map[Int, BotStrategy[?]] =
      state.getPropsOfTheCurrentGame.map(_.botStrategies).getOrElse(Map.empty)

    div(
      `class` := "container py-4 d-flex flex-column",
      height := "100%",
      minHeight := "0",
      div(
        `class` := "d-flex align-items-center mb-4",
        button(
          `class` := "btn btn-outline-light me-3",
          "<-",
          onClick --> Callback {
            eventHandler(CHANGE_TO_TAB(3))
          }
        ),
        h1(`class` := "mb-0", color := "yellow", "Manage bots")
      ),
      div(
        `class` := "card mx-auto d-flex flex-column flex-grow-1 w-100",
        maxWidth := "600px",
        minHeight := "0",
        div(
          `class` := "card-body d-flex flex-column",
          minHeight := "0",
          h2(`class` := "card-title", "Current bots"),
          p(
            `class` := "text-muted",
            s"${bots.size} ${
                if (bots.size == 1) "bot" else "bots"
              } in this room"
          ),
          if (bots.isEmpty)
            p(`class` := "text-muted mb-4", "No bots have been added yet.")
          else
            ul(
              `class` := "list-unstyled mb-4 flex-grow-1",
              minHeight := "0",
              overflowY := "auto",
              bots
                .map(bot =>
                  li(
                    `class` := "card mb-3",
                    div(
                      `class` := "card-body",
                      botStrategies.size match {
                        case 0 => botRow0(bot)(eventHandler)
                        case _ =>
                          val ar: List[GameRole] = frontendUniverse
                            .availableRolesPlusRoleOfPlayerWithId(bot.id)
                          botRow1(bot, botStrategies, ar)(
                            eventHandler
                          )
                      }
                    )
                  )
                )
                .toTagMod
            ),
          button(
            `class` := "btn btn-primary w-100",
            "ADD BOT",
            onClick --> Callback {
              eventHandler(DispatchActionWithToken(AddBot))
            }
          )
        )
      )
    )
  }

  private def botRow0(
      bot: Bot
  )(eventHandler: EventLoop.EventHandler[DispatchActionWithToken]) =
    div(
      `class` := "d-flex flex-column w-100",
      div(
        `class` := "d-flex justify-content-center align-items-center gap-2 fw-bold mb-2",
        span(bot.displayName),
        if (bot.live)
          span(`class` := "badge bg-success", "LIVE")
        else TagMod.empty
      ),
      div(
        `class` := "d-flex justify-content-center",
        button(
          `class` := "btn btn-outline-danger btn-sm",
          "Kick bot",
          onClick --> Callback {
            eventHandler(DispatchActionWithToken(KickPlayer(bot.id)))
          }
        )
      )
    )

  private def botRow1(
      bot: Bot,
      botStrategies: Map[Int, BotStrategy[?]],
      availableRoles: List[GameRole]
  )(eventHandler: EventLoop.EventHandler[DispatchActionWithToken]) = {
    val selectedStrategyDescription = bot.strategyNumber
      .flatMap(botStrategies.get)
      .map(_.description)

    div(
      `class` := "d-flex flex-column w-100",
      div(
        `class` := "d-flex justify-content-center align-items-center gap-2 fw-bold mb-2",
        span(bot.displayName),
        if (bot.live)
          span(`class` := "badge bg-success", "LIVE")
        else TagMod.empty
      ),
      selectedStrategyDescription
        .map(description =>
          div(
            marginLeft := "-10px",
            `class` := "d-flex align-items-center mb-1",
            span(
              `class` := "badge rounded-pill bg-success",
              title := description,
              "i"
            )
          )
        )
        .getOrElse(TagMod.empty),
      div(
        `class` := "d-flex align-items-center gap-2",
        div(
          `class` := "position-relative flex-grow-1",
          select(
            `class` := "form-select w-100",
            aria.label := s"Select strategy for ${bot.displayName}",
            disabled := bot.role.isDefined,
            defaultValue := bot.strategyNumber.map(_.toString).getOrElse(""),
            onChange ==> { (e: ReactEventFrom[HTMLSelectElement]) =>
              Callback {
                val selectedStrategyNumber = e.target.value
                if (selectedStrategyNumber.nonEmpty)
                  eventHandler(
                    DispatchActionWithToken(
                      AddStrategyToBot(bot.id, selectedStrategyNumber.toInt)
                    )
                  )
              }
            },
            option(value := "", disabled := true, "Select a strategy"),
            botStrategies.toList
              .sortBy(_._1)
              .map { case (strategyNumber, strategy) =>
                option(
                  value := strategyNumber,
                  strategy.name
                )
              }
              .toTagMod
          )
        ),
        select(
          `class` := "form-select flex-grow-1",
          aria.label := s"Select role for ${bot.displayName}",
          disabled := bot.strategyNumber.isEmpty || bot.live,
          defaultValue := bot.role.map(_.toString).getOrElse(""),
          onChange ==> { (e: ReactEventFrom[HTMLSelectElement]) =>
            Callback {
              val selectedRoleId = e.target.value
              if (selectedRoleId.nonEmpty)
                eventHandler(
                  DispatchActionWithToken(
                    LinkRoleToPlayer(bot.id, selectedRoleId.toInt)
                  )
                )
            }
          },
          option(value := "", disabled := true, "Select a role"),
          availableRoles
            .map(role => option(value := role.roleId, role.toString))
            .toTagMod
        ),
        if (bot.canBeLaunched)
          button(
            `class` := "btn btn-success btn-sm",
            "Launch bot",
            onClick --> Callback {
              eventHandler(DispatchActionWithToken(LaunchBot(bot.id)))
            }
          )
        else TagMod.empty,
        button(
          `class` := "btn btn-outline-danger btn-sm",
          "Kick bot",
          onClick --> Callback {
            eventHandler(DispatchActionWithToken(KickPlayer(bot.id)))
          }
        )
      )
    )
  }

  private def botRow(
      bot: Bot,
      frontendUniverse: FrontendUniverse,
      availableRoles: List[GameRole],
      availableStrategyOptions: TagMod,
      hasAvailableStrategies: Boolean,
      eventHandler: EventLoop.EventHandler[GeneralEvent | PlayerEvent]
  ) = {
    val currentRole = bot.role.flatMap(roleId =>
      frontendUniverse.game
        .flatMap(_.allPossibleRoles.find(_.roleId == roleId))
    )
    val rolesForBot =
      (availableRoles ++ currentRole.toList).distinct.sortBy(_.roleId)

    li(
      `class` := "list-group-item d-flex flex-wrap gap-2 justify-content-between align-items-center",
      span(bot.displayName),
      if (hasAvailableStrategies)
        select(
          `class` := "form-select flex-grow-1",
          maxWidth := "300px",
          defaultValue := bot.strategyNumber.fold("")(_.toString),
          disabled := bot.role.isDefined,
          aria.label := s"Select strategy for ${bot.displayName}",
          onChange ==> { (e: ReactEventFrom[HTMLSelectElement]) =>
            Callback {
              val selectedStrategyNumber = e.target.value
              if (selectedStrategyNumber.nonEmpty)
                eventHandler(
                  DispatchActionWithToken(
                    AddStrategyToBot(bot.id, selectedStrategyNumber.toInt)
                  )
                )
            }
          },
          option(value := "", disabled := true, "Select strategy"),
          availableStrategyOptions
        )
      else TagMod.empty,
      if (bot.strategyNumber.isDefined && bot.role.isEmpty)
        button(
          `class` := "btn btn-outline-secondary btn-sm",
          "Remove strategy",
          onClick --> Callback {
            eventHandler(
              DispatchActionWithToken(RemoveStrategyFromBot(bot.id))
            )
          }
        )
      else TagMod.empty,
      if (bot.strategyNumber.isDefined && rolesForBot.nonEmpty)
        select(
          `class` := "form-select flex-grow-1",
          maxWidth := "250px",
          defaultValue := bot.role.fold("")(_.toString),
          aria.label := s"Select role for ${bot.displayName}",
          onChange ==> { (e: ReactEventFrom[HTMLSelectElement]) =>
            Callback {
              val selectedRoleId = e.target.value
              if (selectedRoleId.nonEmpty)
                eventHandler(
                  DispatchActionWithToken(
                    LinkRoleToPlayer(bot.id, selectedRoleId.toInt)
                  )
                )
            }
          },
          option(value := "", disabled := true, "Select role"),
          rolesForBot
            .map(role => option(value := role.roleId, role.toString))
            .toTagMod
        )
      else
        span(
          `class` := "text-muted",
          if (bot.strategyNumber.isDefined) "No roles available"
          else if (hasAvailableStrategies) "Select a strategy first"
          else "No strategies available"
        ),
      if (bot.role.isDefined && bot.strategyNumber.isDefined)
        button(
          `class` := "btn btn-success btn-sm",
          "Launch bot",
          onClick --> Callback {
            eventHandler(DispatchActionWithToken(LaunchBot(bot.id)))
          }
        )
      else TagMod.empty,
      if (bot.role.isDefined)
        button(
          `class` := "btn btn-outline-secondary btn-sm",
          "Unassign role",
          onClick --> Callback {
            eventHandler(
              DispatchActionWithToken(UnlinkPlayerFromRole(bot.id))
            )
          }
        )
      else TagMod.empty,
      button(
        `class` := "btn btn-outline-danger btn-sm",
        "Kick bot",
        onClick --> Callback {
          eventHandler(DispatchActionWithToken(KickPlayer(bot.id)))
        }
      )
    )
  }

}
