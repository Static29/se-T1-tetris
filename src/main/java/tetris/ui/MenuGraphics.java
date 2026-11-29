package tetris.ui;

import java.util.List;
import java.util.function.IntConsumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontSmoothingType;
import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;

/** 텍스트 메뉴와 같은 동작을 사용하는 GUI 카드 메뉴. */
final class MenuGraphics {
    static void enter(VBox view) {
        view.getOnKeyPressed().handle(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                "", "", javafx.scene.input.KeyCode.ENTER, false, false, false, false));
    }
    static void render(VBox parent, String title, List<String> items, int selected,
                       String footer, IntConsumer activate) {
        parent.setSpacing(10);
        parent.setStyle("-fx-background-color: linear-gradient(to bottom right, #190c14, #08090e);");
        Text heading = text(title, title.equals("T1 TETRIS") ? 48 : 30);
        if (title.equals("T1 TETRIS")) heading.setFont(Font.font("Arial", FontWeight.BOLD, FontPosture.ITALIC, 48));
        heading.setFill(Color.web("#ff304f"));
        heading.setEffect(new DropShadow(18, Color.web("#e0003b", .65)));
        VBox cards = new VBox(8); cards.setMaxWidth(540);
        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            VBox card = new VBox(text(items.get(i), items.size() > 7 ? 16 : 19));
            card.setAlignment(Pos.CENTER); card.setPadding(new Insets(items.size() > 7 ? 7 : 13, 22, items.size() > 7 ? 7 : 13, 22));
            card.setStyle("-fx-background-radius: 9; -fx-border-radius: 9; -fx-border-width: 2; -fx-background-color: "
                    + (i == selected ? "#351320; -fx-border-color: #ff304f;" : "#14131c; -fx-border-color: #332735;")
                    + " -fx-cursor: hand;");
            if (i == selected) card.setEffect(new DropShadow(12, Color.web("#ff164b", .3)));
            card.setOnMouseClicked(e -> { activate.accept(index); parent.requestFocus(); });
            cards.getChildren().add(card);
        }
        Text hint = text(footer, 14); hint.setWrappingWidth(540); hint.setFill(Color.web("#aaa5b5"));
        parent.getChildren().setAll(heading, cards, hint);
    }
    private static Text text(String value, int size) {
        Text text = new Text(value); text.setFont(Font.font("Malgun Gothic", FontWeight.BOLD, size));
        text.getProperties().put("tetris.gui.styled", true);
        text.setFontSmoothingType(FontSmoothingType.LCD); text.setTextAlignment(TextAlignment.CENTER);
        text.setFill(Color.WHITESMOKE); return text;
    }
}
