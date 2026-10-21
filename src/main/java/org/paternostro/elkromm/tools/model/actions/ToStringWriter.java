package org.paternostro.elkromm.tools.model.actions;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.dto.Credential;
import org.paternostro.elkromm.dto.Expansion;
import org.paternostro.elkromm.dto.Keyboard;
import org.paternostro.elkromm.dto.PSTNGSM;
import org.paternostro.elkromm.dto.ParametersEnablings;
import org.paternostro.elkromm.dto.PhoneNumbersSendingCodes;
import org.paternostro.elkromm.dto.PhoneParameters;
import org.paternostro.elkromm.dto.Reader;
import org.paternostro.elkromm.dto.SMSs;
import org.paternostro.elkromm.dto.TimeProgrammer;
import org.paternostro.elkromm.tools.model.Model;

/**
 * Dumps the {@link Model} using DTOs' {@code toString()} methods.
 * <p>
 * Copyright Ugo Paternostro 2026. Licensed under the EUPL-1.2 or later.
 */
public class ToStringWriter extends AbstractStreamWriter implements ModelWriter
{
    /**
     * Creates the writer.
     *
     * @param param the stream to write to
     */
    public ToStringWriter(OutputStream param)
    {
        super(param);
    }

    @Override
    public void write(Model model) throws ElkrommException, IOException
    {
        PrintWriter pw = new PrintWriter(os);

        pw.printf("\n****************************\n");
        pw.printf("*** AREAS AND PARTITIONS ***\n");
        pw.printf("****************************\n");
        pw.printf("Areas number: %d\n", model.areasAndPartitions.getAreaNum());
        pw.printf("Partitions number: %d\n", model.areasAndPartitions.getPartitionNum());
        pw.println(model.areasAndPartitions);

        pw.printf("\n************************\n");
        pw.printf("*** C200B PARAMETERS ***\n");
        pw.printf("************************\n");
        pw.println(model.c200bParameters);
        
        pw.printf("\n************\n");
        pw.printf("*** KEYS ***\n");
        pw.printf("************\n");
        pw.printf("Keys number: %d\n", model.keys.length);

        for (Credential k : model.keys) {
            pw.println(k);
        }

        Expansion[] es = model.expansions;

        if (es != null) {
            pw.printf("\n******************\n");
            pw.printf("*** EXPANSIONS ***\n");
            pw.printf("******************\n");
            pw.printf("Expansions number: %d\n", es.length);

            for (Expansion e : es) {
                pw.println(e);
            }
        }

        pw.printf("\n****************\n");
        pw.printf("*** PSTN GSM ***\n");
        pw.printf("****************\n");
        pw.println(model.pstnGsm);

        pw.printf("\n****************************\n");
        pw.printf("*** PARAMETERS ENABLINGS ***\n");
        pw.printf("****************************\n");
        pw.println(model.parametersEnablings);

        pw.printf("\n***********************************\n");
        pw.printf("*** PHONE NUMBERS SENDING CODES ***\n");
        pw.printf("***********************************\n");
        pw.println(model.phoneNumbersSendingCodes);

        pw.printf("\n************************\n");
        pw.printf("*** PHONE PARAMETERS ***\n");
        pw.printf("************************\n");
        pw.println(model.phoneParameters);

        Reader[] rs = model.readers;

        if (rs != null) {
            pw.printf("\n***************\n");
            pw.printf("*** READERS ***\n");
            pw.printf("***************\n");
            pw.printf("Readers number: %d\n", rs.length);

            for (Reader r : rs) {
                pw.println(r);
            }
        }

        pw.printf("\n************\n");
        pw.printf("*** SMSs ***\n");
        pw.printf("************\n");
        pw.println(model.sMSs);

        pw.printf("\n***********************\n");
        pw.printf("*** TIME PROGRAMMER ***\n");
        pw.printf("***********************\n");
        pw.println(model.timeProgrammer);

        Credential[]    us = model.users;

        pw.printf("\n*************\n");
        pw.printf("*** USERS ***\n");
        pw.printf("*************\n");
        pw.printf("Users number: %d\n", us.length);

        for (Credential u : us) {
            pw.println(u);
        }

        Keyboard[] kps = model.keypads;

        if (kps != null) {
            pw.printf("\n***************\n");
            pw.printf("*** KEYPADS ***\n");
            pw.printf("***************\n");
            pw.printf("Keypads number: %d\n", kps.length);

            for (Keyboard k : kps) {
                pw.println(k);
            }
        }

        pw.flush();
    }
}
