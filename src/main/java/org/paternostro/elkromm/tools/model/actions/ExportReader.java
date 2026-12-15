package org.paternostro.elkromm.tools.model.actions;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.SortedSet;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkrommUtils;
import org.paternostro.elkromm.ElkronCommand;
import org.paternostro.elkromm.packet.ElkrommPacket;
import org.paternostro.elkromm.tools.CopyConfig;
import org.paternostro.elkromm.tools.model.Model;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads a Hi-Connect export file ({@link org.paternostro.elkromm.tools.Medium#EXPORT}).
 * <p>
 * The stream must start with the {@link CopyConfig#MAGIC} signature. The packets that follow are
 * put together (a payload can span several packets), deserialized with the elkromm serializers
 * and stored in the model; unexpected commands are logged and skipped.
 * {@link Model#plantCode} is set from the first packet, but the file holds only the first four
 * digits of the code, so the last four are zeroed: callers that need the whole code set it
 * themselves.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 */
public class ExportReader extends AbstractStreamReader implements ModelReader
{
    /**
     * Logger of this class.
     */
    public static final Logger logger = LoggerFactory.getLogger(ExportReader.class);

    /**
     * Creates the reader.
     *
     * @param param the stream to read from
     */
    public ExportReader(InputStream param)
    {
        super(param);
    }

    /**
     * {@inheritDoc}
     *
     * @throws ElkrommException if the file is too short to contain the signature, the signature
     *         is wrong, its packets cannot be decoded, or it ends in the middle of a packet
     */
    @Override
    public Model read() throws ElkrommException, IOException
    {
        Model               retval = null;
        byte[]              magic = new byte[8];
        PushbackInputStream in = new PushbackInputStream(is, 1);

        if (readFully(in, magic) == magic.length) {
            if (CopyConfig.MAGIC.equals(new String(magic))) {
                Map<ElkronCommand, SortedSet<ElkrommPacket>>    cmdPayloads = new HashMap<>();
                ElkrommPacket                                   packet = null;
                byte[]                                          payload;
                ElkrommFactory                                  factory = ElkrommFactory.getFactory();

                retval = new Model();

                // the end of the file is found by reading, not with available(), which is not reliable
                // on a pipe or on the standard input
                while (hasMore(in)) {
                    packet = ElkrommPacket.deserialize(in);

                    if (packet == null) {
                        logger.error("The file ends in the middle of a packet");
                        throw new ElkrommException("The file ends in the middle of a packet");
                    }

                    logger.debug(packet.toString());

                    if (retval.plantCode == -1) {
                        // the two bytes are BCD, each one holding two digits of the plant code
                        try {
                            retval.plantCode = ElkrommUtils.dcbByte((byte) packet.getPlantCode12()) * 1000000 + ElkrommUtils.dcbByte((byte) packet.getPlantCode34()) * 10000;
                        } catch (IllegalArgumentException e) {
                            throw new ElkrommException("Invalid plant code in packet " + packet, e);
                        }
                    }

                    if ((payload = packet.cachePayload(cmdPayloads)) != null) {
                        // Deserializzazione e memorizzazione nel modello
                        switch (packet.getCommand()) {
                            case PERIPHERAL_UNITS_ADDRESSES:
                                retval.peripheralUnits = factory.getPeripheralUnitsSerializer().deserialize(payload);
                                break;
                            case SET_EXPANSIONS:
                                retval.expansions = factory.getExpansionsSerializer().deserialize(payload);
                                break;
                            case SET_KEYPADS:
                                retval.keypads = factory.getKeypadsSerializer().deserialize(payload);
                                break;
                            case READER_PROGRAMMING:
                                retval.readers = factory.getReadersSerializer().deserialize(payload);
                                break;
                            case SET_TIME_PROGRAMMER:
                                retval.timeProgrammer = factory.getTimeProgrammerSerializer().deserialize(payload);
                                break;
                            case SET_PARTITIONS_AND_AREAS:
                                retval.areasAndPartitions = factory.getAreasAndPartitionsSerializer().deserialize(payload);
                                break;
                            case SET_PHONE_PARAMETERS:
                                retval.phoneParameters = factory.getPhoneParametersSerializer().deserialize(payload);
                                break;
                            case SET_PHONE_NUMBERS:
                                retval.phoneNumbersSendingCodes = factory.getPhoneNumbersSendingCodesSerializer().deserialize(payload);
                                break;
                            case SET_C200B:
                                retval.c200bParameters = factory.getC200bParametersSerializer().deserialize(payload);
                                break;
                            case SET_SMS:
                                retval.sMSs = factory.getSMSsSerializer().deserialize(payload);
                                break;
                            case SET_PSTN_GSM:
                                retval.pstnGsm = factory.getPSTNGSMSerializer().deserialize(payload);
                                break;
                            case SET_USERS:
                                retval.users = factory.getUsersSerializer().deserialize(payload);
                                break;
                            case SET_KEYS:
                                retval.keys = factory.getKeysSerializer().deserialize(payload);
                                break;
                            case SET_PARAMETERS_ENABLINGS:
                                retval.parametersEnablings = factory.getParametersEnablingsSerializer().deserialize(payload);
                                break;
                            default:
                                logger.warn("Unexpected command " + packet.getCommand());
                                break;
                        }
                    }
                }
            } else {
                logger.error("Wrong file signature");
                throw new ElkrommException("Wrong signature, \"" + CopyConfig.MAGIC + "\" expected");
            }
        } else {
            logger.error("Cannot read file signature");
            throw new ElkrommException("Cannot read file signature");
        }

        return retval;
    }

    /**
     * Reads until the buffer is full or the stream ends: a single {@code read()} on a pipe can return
     * less than asked even when more data is coming.
     *
     * @return the number of bytes read, less than the buffer length only at the end of the stream
     */
    private static int readFully(InputStream in, byte[] buffer) throws IOException
    {
        int total = 0;
        int count;

        while (total < buffer.length && (count = in.read(buffer, total, buffer.length - total)) >= 0) {
            total += count;
        }

        return total;
    }

    /**
     * Tells if the stream has at least one more byte, waiting for it if needed.
     */
    private static boolean hasMore(PushbackInputStream in) throws IOException
    {
        int next = in.read();

        if (next < 0) {
            return false;
        }

        in.unread(next);

        return true;
    }
}
