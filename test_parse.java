import com.example.voiceassistant.features.DialogueHarness;
import java.io.IOException;
import java.util.List;

public class TestParse {
    public static void main(String[] args) throws IOException {
        List com.example.voiceassassistant.features.DialogueHarness.Dialogue d = DialogueHarness.parse("dialogues/tamil.dlg");
        System.out.println("Number of dialogues: " + d.size());
        for (com.example.voiceassistant.features.DialogueHarness.Dialogue dialogue : d) {
            System.out.println("ID: " + dialogue.id + ", title: " + dialogue.title);
            System.out.println("Steps: " + dialogue.steps.size());
            for (String[] step : dialogue.steps) {
                System.out.println("  Step: " + step[0] + " | " + step[1]);
            }
        }
    }
}
