package chat.ui

import gbge.shared.{FrontendPlayer, Player}
import japgolly.scalajs.react.vdom.TagOf
import japgolly.scalajs.react.vdom.all.*
import org.scalajs.dom.html.Div

object Directives {
  def messageDisplayer(
      name: String,
      message: String,
      stableKey: String
  ): TagOf[Div] = {
    div(
      key := stableKey,
      color := "yellow",
      fontSize := "xx-large",
      border := "solid 1px blue",
      marginBottom := "10px",
      paddingLeft := "10px",
      name + " - " + message
    )
  }

  def players(players: List[Player]): TagOf[Div] = {
    val playersWithTheirRole = players.map(x => {
      x.role match {
        case None       => x.displayName
        case Some(role) => x.displayName + " - Speaker" + role
      }
    })
    div(
      color := "yellow",
      h1(textAlign := "center", textDecoration := "underline", "PLAYERS:"),
      playersWithTheirRole
        .map(
          div(
            fontSize := "xx-large",
            border := "solid 1px green",
            marginBottom := "10px",
            paddingLeft := "10px",
            _
          )
        )
        .toTagMod
    )
  }
}
