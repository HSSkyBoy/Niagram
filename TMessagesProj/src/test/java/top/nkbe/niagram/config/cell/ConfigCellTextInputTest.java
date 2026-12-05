package top.nkbe.niagram.config.cell;

import org.junit.Test;
import top.nkbe.niagram.config.ConfigItem;

import static org.junit.Assert.assertEquals;

public class ConfigCellTextInputTest {

    @Test
    public void configCellTextInput_usesProvidedCustomTitleForDialog() {
        ConfigItem item = new ConfigItem("DefaultScheduledTime", ConfigItem.configTypeInt, 15);
        ConfigCellTextInput cell = new ConfigCellTextInput(
                "Default delay",
                item,
                "15",
                null,
                s -> s
        );
        assertEquals("Default delay", cell.getDialogTitle());
        assertEquals("DefaultScheduledTime", cell.getKey());
    }

    @Test
    public void configCellTextInput2_usesProvidedCustomTitleForDialog() {
        ConfigItem item = new ConfigItem("CustomHostKey", ConfigItem.configTypeString, "");
        ConfigCellTextInput2 cell = new ConfigCellTextInput2(
                "Custom Server Host",
                item,
                "example.com",
                null
        );
        assertEquals("Custom Server Host", cell.getDialogTitle());
        assertEquals("CustomHostKey", cell.getKey());
    }
}
