package org.paternostro.elkromm.tools.model.actions;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkrommUtils;
import org.paternostro.elkromm.dto.Checksums;
import org.paternostro.elkromm.dto.Credential;
import org.paternostro.elkromm.dto.PeripheralUnits;
import org.paternostro.elkromm.dto.SystemStatus;
import org.paternostro.elkromm.serializer.ElkrommSerializer;
import org.paternostro.elkromm.tools.model.Model;

/**
 * Writes a model to a panel ({@link org.paternostro.elkromm.tools.Medium#PANEL}), replacing its
 * configuration, through a logged-in facade.
 * <p>
 * The panel is checked first by {@link #verify(Model)}, which {@link #write(Model)} calls by
 * itself if nobody did. The model is then written one block at a time: areas and partitions,
 * users, keys, expansions, keypads, readers, phone numbers and sending codes, phone parameters,
 * PSTN/GSM, SMSs, C200B parameters, time programmer and parameters enablings. A part of the model
 * that is {@code null} (for instance the users and keys of a model without credentials) is not
 * written: its block is left as it is on the panel, and checked not to change. Every block is
 * serialized before the first one is written.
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
    private final List<String>  warnings = new ArrayList<>();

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
        warnings.clear();

        // check peripheral units compatibility between source model and destination panel
        PeripheralUnits dstPu = facade.getPeripheralUnitsAddresses();
        List<String>    errors = new ArrayList<>();

        if (model.peripheralUnits != null) {
            checkUnits("expansion", model.peripheralUnits.getExpansionNum(), dstPu.getExpansionNum(), model.peripheralUnits::getExpansionAddress, dstPu::getExpansionAddress, errors);
            checkUnits("keypad", model.peripheralUnits.getKeypadNum(), dstPu.getKeypadNum(), model.peripheralUnits::getKeypadAddress, dstPu::getKeypadAddress, errors);
            checkUnits("reader", model.peripheralUnits.getReaderNum(), dstPu.getReaderNum(), model.peripheralUnits::getReaderAddress, dstPu::getReaderAddress, errors);
        }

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

        checkCredentialPartitions(model);

        if (errors.size() > 0) {
            throw new ElkrommException(String.join("; ", errors));
        }

        baseline = facade.getChecksums();
    }

    /**
     * Returns the warnings of the last {@link #verify(Model)}: the users and the keys of the panel
     * that the model leaves alone, but that are associated to partitions the new configuration
     * does not have.
     *
     * @return the warnings
     */
    @Override
    public List<String> getWarnings()
    {
        return Collections.unmodifiableList(new ArrayList<>(warnings));
    }

    /**
     * If the model does not write the users or the keys, the ones on the panel stay as they are:
     * warns about those associated to partitions that will not exist any more. A credential
     * associated to all the partitions (the {@code 0xFF} mask, which Hi-Connect shows as associated
     * to the system) is not affected by the number of partitions, and is not reported.
     */
    private void checkCredentialPartitions(Model model) throws ElkrommException
    {
        if (model.areasAndPartitions == null) {
            return;
        }

        int partitions = model.areasAndPartitions.getPartitionNum();

        if (model.users == null) {
            checkPartitions("User", facade.getUsers(), partitions);
        }

        if (model.keys == null) {
            checkPartitions("Key", facade.getKeys(), partitions);
        }
    }

    private void checkPartitions(String what, Credential[] credentials, int partitions)
    {
        for (int i = 0; i < credentials.length; i++) {
            boolean[]       associated = credentials[i].getAssociatedPartitions();
            List<Integer>   lost = new ArrayList<>();
            int             kept = 0;
            boolean         all = true;

            for (int p = 0; p < associated.length; p++) {
                all &= associated[p];

                if (associated[p]) {
                    if (p < partitions) {
                        kept++;
                    } else {
                        lost.add(p + 1);
                    }
                }
            }

            if (!all && !lost.isEmpty()) {
                warnings.add(String.format("%s %d \"%s\" is associated to partition(s) %s, which will not exist%s",
                        what, i + 1, credentials[i].getName().trim(), lost, kept == 0 ? " (no partition left)" : ""));
            }
        }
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

    /**
     * Adds a block to the list: a block to write if the part of the model is there, one to leave
     * as it is if it is not.
     */
    private <T> void addBlock(List<Block> blocks, String name, ToIntFunction<Checksums> checksum, T part, ElkrommSerializer<T> serializer, BlockAction write)
    {
        blocks.add(part == null ?
                Block.untouched(name, checksum) :
                new Block(name, checksum, ElkrommUtils.getBlockChecksum(serializer.serialize(part)), write));
    }

    private List<Block> buildBlocks(Model model) throws ElkrommException
    {
        ElkrommFactory  f = ElkrommFactory.getFactory();
        List<Block>     blocks = new ArrayList<>();

        addBlock(blocks, "Areas and partitions", Checksums::getAreasAndPartitions, model.areasAndPartitions, f.getAreasAndPartitionsSerializer(), () -> facade.setAreasAndPartitions(model.areasAndPartitions));
        addBlock(blocks, "Users", Checksums::getUsers, model.users, f.getUsersSerializer(), () -> facade.setUsers(model.users));
        addBlock(blocks, "Keys", Checksums::getKeys, model.keys, f.getKeysSerializer(), () -> facade.setKeys(model.keys));
        addBlock(blocks, "Expansions", Checksums::getNodes, model.expansions, f.getExpansionsSerializer(), () -> facade.setExpansions(model.expansions));
        addBlock(blocks, "Keypads", Checksums::getKeypads, model.keypads, f.getKeypadsSerializer(), () -> facade.setKeypads(model.keypads));
        addBlock(blocks, "Readers", Checksums::getReaders, model.readers, f.getReadersSerializer(), () -> facade.setReaders(model.readers));
        addBlock(blocks, "Phone numbers & sending codes", Checksums::getTelephoneNumbers, model.phoneNumbersSendingCodes, f.getPhoneNumbersSendingCodesSerializer(), () -> facade.setPhoneNumbersSendingCodes(model.phoneNumbersSendingCodes));
        addBlock(blocks, "Phone parameters", Checksums::getTelephoneParameters, model.phoneParameters, f.getPhoneParametersSerializer(), () -> facade.setPhoneParameters(model.phoneParameters));
        addBlock(blocks, "PSTN GSM", Checksums::getPstnGsm, model.pstnGsm, f.getPSTNGSMSerializer(), () -> facade.setPSTNGSM(model.pstnGsm));
        addBlock(blocks, "SMSs", Checksums::getSms, model.sMSs, f.getSMSsSerializer(), () -> facade.setSMSs(model.sMSs));
        addBlock(blocks, "C200b parameters", Checksums::getEvents, model.c200bParameters, f.getC200bParametersSerializer(), () -> facade.setC200bParameters(model.c200bParameters));
        addBlock(blocks, "Time programmer", Checksums::getTimeProgrammer, model.timeProgrammer, f.getTimeProgrammerSerializer(), () -> facade.setTimeProgrammer(model.timeProgrammer));
        addBlock(blocks, "Parameters enablings", Checksums::getSystem, model.parametersEnablings, f.getParametersEnablingsSerializer(), () -> facade.setParametersEnablings(model.parametersEnablings));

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
