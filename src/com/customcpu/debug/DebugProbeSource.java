package com.customcpu.debug;

import de.neemann.digital.draw.library.ComponentManager;
import de.neemann.digital.draw.library.ComponentSource;
import de.neemann.digital.draw.library.ElementLibrary;
import de.neemann.digital.draw.library.InvalidNodeException;
import de.neemann.digital.draw.shapes.GenericShape;
import de.neemann.digital.gui.Main;

public class DebugProbeSource implements ComponentSource {

    @Override
    public void registerComponents(ComponentManager manager) throws InvalidNodeException {
        manager.addComponent("Custom CPU/Debug", DebugProbe.DESCRIPTION, (attr, inputs, outputs) ->
                new GenericShape(
                        "DebugProbe",
                        inputs,
                        outputs,
                        attr.getLabel(),
                        true,
                        5
                )
        );
    }

    public static void main(String[] args) {
        new Main.MainBuilder()
                .setLibrary(new ElementLibrary().registerComponentSource(new DebugProbeSource()))
                .openLater();
    }
}
