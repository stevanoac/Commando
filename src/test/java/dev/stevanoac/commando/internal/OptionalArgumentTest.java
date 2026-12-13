package dev.stevanoac.commando.internal;

import dev.stevanoac.commando.Commando;
import dev.stevanoac.commando.adapter.IntegerAdapter;
import dev.stevanoac.commando.annotation.Optional;
import org.bukkit.command.CommandSender;
import org.junit.Test;

import java.lang.reflect.Method;

import static org.junit.Assert.*;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

public class OptionalArgumentTest {

    public static class PageCommand {
        boolean called;
        Integer page = -1;

        public void page(CommandSender sender, @Optional Integer page) {
            called = true;
            this.page = page;
        }
    }

    @Test
    public void optionalArgumentIsNullWhenOmittedAndParsedWhenGiven() throws Exception {
        PageCommand command = new PageCommand();
        Method method = PageCommand.class.getMethod("page", CommandSender.class, Integer.class);
        RouteHandler handler = new RouteHandler(method, command, "test", "", "", true, 0, "", "");

        Commando framework = mock(Commando.class);
        doReturn(new IntegerAdapter()).when(framework).getAdapter(Integer.class);
        CommandSender sender = mock(CommandSender.class);

        handler.execute(sender, "test", new String[0], framework);
        assertTrue(command.called);
        assertNull(command.page);

        handler.execute(sender, "test", new String[]{"3"}, framework);
        assertEquals(Integer.valueOf(3), command.page);

        assertTrue(handler.getUsageSyntax("test").matches("/test \\[\\w+]"));
    }

    public static class PrimitiveCommand {
        public void page(CommandSender sender, @Optional int page) {
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void optionalPrimitiveIsRejected() throws Exception {
        Method method = PrimitiveCommand.class.getMethod("page", CommandSender.class, int.class);
        new RouteHandler(method, new PrimitiveCommand(), "test", "", "", true, 0, "", "");
    }
}
