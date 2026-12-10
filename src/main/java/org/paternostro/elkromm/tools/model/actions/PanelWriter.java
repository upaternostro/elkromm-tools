package org.paternostro.elkromm.tools.model.actions;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkrommUtils;
import org.paternostro.elkromm.dto.Checksums;
import org.paternostro.elkromm.dto.PeripheralUnits;
import org.paternostro.elkromm.dto.SystemStatus;
import org.paternostro.elkromm.tools.model.Model;

/**
 * Writes a model to a panel ({@link org.paternostro.elkromm.tools.Medium#PANEL}), replacing its
 * configuration, through a logged-in facade.
 * <p>
 * The panel is checked first by {@link #verify(Model)}, which {@link #write(Model)} calls by
 * itself if nobody did. The model is then written one block at a time: areas and partitions,
 * users, keys, expansions, keypads, readers, phone numbers and sending codes, phone parameters,
 * PSTN/GSM, SMSs, C200B parameters, time programmer and parameters enablings; keypads and readers
 * only if the model has them. Every block is serialized before the first one is written.
 * <p>
 * Before the first block, and after each one, the checksums kept by the panel are read and all of
 * them are checked: a block already written must have the checksum of what was written, and one
 * not written yet must still have the checksum it had when the panel was verified, otherwise
 * someone else (for instance from a keypad) has changed it. At the first mismatch the writer
 * stops by throwing an exception that names the block. Nothing is rolled back: the panel keeps
 * the blocks written until then, so the caller should have saved its configuration beforehand.
 * <p>
 * The plant code and PIN used are those of the facade: {@link Model#plantCode} is not written.
 * The writer remembers the state of the panel read by {@link #verify(Model)} until
 * {@link #write(Model)} ends, successfully or not.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 */
public class PanelWriter extends AbstractPanelAction implements ModelWriter
{
    private Checksums   baseline;

    /**
     * Creates the writer.
     *
     * @param param the facade to use, which must be logged in
     * @throws IllegalStateException if the facade is not logged in
     */
    public PanelWriter(ElkrommFacade param)
    {
        super(param);

        this.baseline = null;
    }

    private void checkUnits(String what, int expectedNum, int foundNum,
                            IntUnaryOperator expectedAddr, IntUnaryOperator foundAddr,
                            List<String> errors)
    {
        if (expectedNum != foundNum) {
            errors.add(String.format("Expected %d %s(s), found %d", expectedNum, what, foundNum));
            return;
        }

        for (int i = 0; i < expectedNum; i++) {
            if (expectedAddr.applyAsInt(i) != foundAddr.applyAsInt(i)) {
                errors.add(String.format("Wrong %d %s address, expected %d found %d",
                        i, what, expectedAddr.applyAsInt(i), foundAddr.applyAsInt(i)));
            }
        }
    }

    /**
     * {@inheritDoc}
     * <p>
     * The panel must have the same expansions, keypads and readers as the model, at the same
     * addresses, and no partition may be armed. When the check passes, the checksums of the panel
     * are read and kept as the reference for {@link #write(Model)}.
     *
     * @throws ElkrommException if the check fails (the message lists all the differences found)
     *         or the panel cannot be read
     */
    @Override
    public void verify(Model model) throws ElkrommException
    {
        // check peripheral units compatibility between source model and destination panel
        PeripheralUnits dstPu = facade.getPeripheralUnitsAddresses();
        List<String>    errors = new ArrayList<>();

        checkUnits("expansion", model.peripheralUnits.getExpansionNum(), dstPu.getExpansionNum(), model.peripheralUnits::getExpansionAddress, dstPu::getExpansionAddress, errors);
        checkUnits("keypad", model.peripheralUnits.getKeypadNum(), dstPu.getKeypadNum(), model.peripheralUnits::getKeypadAddress, dstPu::getKeypadAddress, errors);
        checkUnits("reader", model.peripheralUnits.getReaderNum(), dstPu.getReaderNum(), model.peripheralUnits::getReaderAddress, dstPu::getReaderAddress, errors);

        // check partition activation status
        SystemStatus    ss = facade.getSystemStatus();
        int             activePartitions = 0;

        for (boolean active : ss.getActivePartitions()) {
            if (active) {
                activePartitions++;
            }
        }

        if (activePartitions != 0) {
            errors.add(String.format("Found %d active partition(s): %s", activePartitions, Arrays.toString(ss.getActivePartitions())));
        }

        if (errors.size() > 0) {
            throw new ElkrommException(String.join("; ", errors));
        }

        baseline = facade.getChecksums();
    }

    @FunctionalInterface
    private interface BlockAction
    {
        void run() throws ElkrommException;
    }

    private static final class Block
    {
        final String                    name;
        final ToIntFunction<Checksums>  checksum; // which field of Checksums belongs to this block
        final int                       expected; // checksum of the block as we are going to write it
        final BlockAction               write;

        Block(String name, ToIntFunction<Checksums> checksum, int expected, BlockAction write)
        {
            this.name       = name;
            this.checksum   = checksum;
            this.expected   = expected;
            this.write      = write;
        }

        static Block untouched(String name, ToIntFunction<Checksums> checksum)
        {
            return new Block(name, checksum, 0, null);
        }
    }

    private List<Block> buildBlocks(Model model) throws ElkrommException
    {
        ElkrommFactory  f = ElkrommFactory.getFactory();
        List<Block>     blocks = new ArrayList<>();

        blocks.add(new Block("Areas and partitions", Checksums::getAreasAndPartitions,
                ElkrommUtils.getBlockChecksum(f.getAreasAndPartitionsSerializer().serialize(model.areasAndPartitions)),
                () -> facade.setAreasAndPartitions(model.areasAndPartitions)));
        blocks.add(new Block("Users", Checksums::getUsers,
                ElkrommUtils.getBlockChecksum(f.getUsersSerializer().serialize(model.users)),
                () -> facade.setUsers(model.users)));
        blocks.add(new Block("Keys", Checksums::getKeys,
                ElkrommUtils.getBlockChecksum(f.getKeysSerializer().serialize(model.keys)),
                () -> facade.setKeys(model.keys)));
        blocks.add(new Block("Expansions", Checksums::getNodes,
                ElkrommUtils.getBlockChecksum(f.getExpansionsSerializer().serialize(model.expansions)),
                () -> facade.setExpansions(model.expansions)));
        blocks.add(model.peripheralUnits.getKeypadNum() > 0 ?
            new Block("Keypads", Checksums::getKeypads,
                    ElkrommUtils.getBlockChecksum(f.getKeypadsSerializer().serialize(model.keypads)),
                    () -> facade.setKeypads(model.keypads)) :
            Block.untouched("Keypads", Checksums::getKeypads));
        blocks.add(model.peripheralUnits.getReaderNum() > 0 ?
            new Block("Readers", Checksums::getReaders,
                    ElkrommUtils.getBlockChecksum(f.getReadersSerializer().serialize(model.readers)),
                    () -> facade.setReaders(model.readers)) :
            Block.untouched("Readers", Checksums::getReaders));
        blocks.add(new Block("Phone numbers & sending codes", Checksums::getTelephoneNumbers,
                ElkrommUtils.getBlockChecksum(f.getPhoneNumbersSendingCodesSerializer().serialize(model.phoneNumbersSendingCodes)),
                () -> facade.setPhoneNumbersSendingCodes(model.phoneNumbersSendingCodes)));
        blocks.add(new Block("Phone parameters", Checksums::getTelephoneParameters,
                ElkrommUtils.getBlockChecksum(f.getPhoneParametersSerializer().serialize(model.phoneParameters)),
                () -> facade.setPhoneParameters(model.phoneParameters)));
        blocks.add(new Block("PSTN GSM", Checksums::getPstnGsm,
                ElkrommUtils.getBlockChecksum(f.getPSTNGSMSerializer().serialize(model.pstnGsm)),
                () -> facade.setPSTNGSM(model.pstnGsm)));
        blocks.add(new Block("SMSs", Checksums::getSms,
                ElkrommUtils.getBlockChecksum(f.getSMSsSerializer().serialize(model.sMSs)),
                () -> facade.setSMSs(model.sMSs)));
        blocks.add(new Block("C200b parameters", Checksums::getEvents,
                ElkrommUtils.getBlockChecksum(f.getC200bParametersSerializer().serialize(model.c200bParameters)),
                () -> facade.setC200bParameters(model.c200bParameters)));
        blocks.add(new Block("Time programmer", Checksums::getTimeProgrammer,
                ElkrommUtils.getBlockChecksum(f.getTimeProgrammerSerializer().serialize(model.timeProgrammer)),
                () -> facade.setTimeProgrammer(model.timeProgrammer)));
        blocks.add(new Block("Parameters enablings", Checksums::getSystem,
                ElkrommUtils.getBlockChecksum(f.getParametersEnablingsSerializer().serialize(model.parametersEnablings)),
                () -> facade.setParametersEnablings(model.parametersEnablings)));

        return blocks;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Calls {@link #verify(Model)} first, unless it has been called since the last write. The
     * panel may be left partially written if this method throws.
     *
     * @throws ElkrommException if the check fails, a block does not read back as written, a block
     *         is changed by someone else (the message names it), or the panel does not answer
     */
    @Override
    public void write(Model model) throws ElkrommException, IOException {
        if (baseline == null) {
            verify(model);
        }

        List<Block> blocks = buildBlocks(model); // serializza tutto PRIMA di toccare la centrale
        Checksums   current = facade.getChecksums();

        try {
            for (int i = 0; i < blocks.size(); i++) {
                compareChecksums(blocks, current, i);

                Block   next = blocks.get(i);

                if (next.write == null) continue; // skip this block as it is "untouched"

                next.write.run();
                current = facade.getChecksums();

                if (next.checksum.applyAsInt(current) != next.expected) {
                    throw new ElkrommException(next.name + " write error, bailing out");
                }
            }

            compareChecksums(blocks, current, blocks.size());
        } finally {
            baseline = null;
        }
    }

    private void compareChecksums(List<Block> blocks, Checksums current, int i) throws ElkrommException {
        // i blocchi già scritti devono valere l'atteso, quelli da scrivere il baseline
        for (int j = 0; j < blocks.size(); j++) {
            Block   b = blocks.get(j);
            int     want = (j < i && b.write != null) ? b.expected : b.checksum.applyAsInt(baseline);

            if (b.checksum.applyAsInt(current) != want) {
                throw new ElkrommException(
                        b.name + (j < i && b.write != null ? " block altered after writing" : " block changed") + ", bailing out");
            }
        }
    }
}
