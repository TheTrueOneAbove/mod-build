package com.trueoneabove.event;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;

public class RegisterCommandsEvent extends Ev {
    private final CommandDispatcher<CommandSourceStack> dispatcher;
    private final CommandBuildContext context;
    public RegisterCommandsEvent(CommandDispatcher<CommandSourceStack> d, CommandBuildContext c) { dispatcher = d; context = c; }
    public CommandDispatcher<CommandSourceStack> getDispatcher() { return dispatcher; }
    public CommandBuildContext getBuildContext() { return context; }
}
