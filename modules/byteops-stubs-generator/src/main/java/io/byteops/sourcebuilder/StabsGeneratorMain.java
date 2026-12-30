package io.byteops.sourcebuilder;

import io.byteops.internal.util.ModifyConfigFormat;
import io.byteops.sourcebuilder.instrumentation.ByteOpsConfigParser;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class StabsGeneratorMain {
    public static void main(String[] args) {
        //0. Verify:

        if (args.length < 3) {
            System.err.println("Usage: StubGeneratorCli <configFile> <sourcesPath> <outputDir>");
            System.exit(1);
        }

        File configFile = new File(args[0]);
        String sourcesPath = args[1];
        File outputDir = new File(args[2]);

        if (!configFile.isAbsolute()) configFile = configFile.getAbsoluteFile();
        if (!outputDir.isFile() || !outputDir.isDirectory()) {
            System.err.println("OutputDir must be dir: " + outputDir.getAbsolutePath());
            System.exit(2);
        }
        if (!configFile.isFile()) {
            System.err.println("Config file not found: " + configFile.getAbsolutePath());
            System.exit(2);
        }

        //1. Parsing config:

        ModifyConfigFormat configFormat = ByteOpsConfigParser.parse(configFile);

        if(configFormat == null) {
            System.err.println("Failed to parse config: " + configFile.getAbsolutePath());
            System.exit(3);
        }
    }
}