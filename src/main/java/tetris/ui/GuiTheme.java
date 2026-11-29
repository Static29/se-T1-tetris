package tetris.ui;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Control;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/** 화면 전환과 동적으로 추가되는 팝업에도 같은 GUI 글꼴을 적용한다. */
final class GuiTheme {
    interface Menu { void setGraphical(boolean graphical); }
    private static final String MODE = "tetris.gui.mode", FONT = "tetris.gui.font", WATCH = "tetris.gui.watch";
    static void apply(Node node, boolean graphical) {
        // 문자 보드의 열 간격은 고정폭 글꼴을 사용해야 한다.
        if (node instanceof ColoredBoardView) return;
        Object previous = node.getProperties().put(MODE, graphical);
        if (Boolean.valueOf(graphical).equals(previous)) return;
        if (node instanceof Menu menu) menu.setGraphical(graphical);
        Font font = node instanceof Text text ? text.getFont()
                : node instanceof Labeled label ? label.getFont()
                : node instanceof TextInputControl input ? input.getFont() : null;
        if (font != null && !Boolean.TRUE.equals(node.getProperties().get("tetris.gui.styled"))) {
            node.getProperties().putIfAbsent(FONT, font);
            Font original = (Font) node.getProperties().get(FONT);
            Font selected = graphical ? Font.font("Malgun Gothic", FontWeight.BOLD, original.getSize()) : original;
            if (node instanceof Text text) text.setFont(selected);
            else if (node instanceof Labeled label) label.setFont(selected);
            else if (node instanceof TextInputControl input) input.setFont(selected);
        }
        if (node instanceof Control) return;
        if (node instanceof Parent parent) {
            if (node.getProperties().putIfAbsent(WATCH, true) == null)
                parent.getChildrenUnmodifiable().addListener((ListChangeListener<Node>) change -> {
                    while (change.next()) if (change.wasAdded())
                        for (Node child : change.getAddedSubList()) apply(child, Boolean.TRUE.equals(node.getProperties().get(MODE)));
                });
            for (Node child : parent.getChildrenUnmodifiable()) apply(child, graphical);
        }
    }
}
