package org.paternostro.elkromm.tools.model.actions;

import java.io.IOException;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.tools.model.Model;

/**
 * Writes a {@link Model} to a {@link org.paternostro.elkromm.tools.Medium}.
 * <p>
 * Implementations get what they need to reach the medium (a stream, a logged-in facade) when
 * they are created, and never close it: whoever opened it closes it.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 */
public interface ModelWriter {
    /**
     * Writes the model.
     *
     * @param model the model to write
     * @throws ElkrommException if the model cannot be encoded or the panel refuses it
     * @throws IOException if writing fails
     */
    void write(Model model) throws ElkrommException, IOException;

    /**
     * Checks that the model can be written to the destination, without changing the destination.
     * A writer that has nothing to check does nothing, which is what this default does.
     * <p>
     * It can be called before {@link #write(Model)}, to refuse a model early; a writer that needs
     * the check may also run it by itself from {@code write()}. All the problems found are
     * reported together, in the message of the exception.
     *
     * @param model the model to verify
     * @throws ElkrommException if the model cannot be written to the destination, or the
     *         destination cannot be read
     */
    default void verify(Model model) throws ElkrommException { }
}
