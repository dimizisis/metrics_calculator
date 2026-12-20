package main;

import gui.GUI;
import infrastructure.entities.Project;
import org.apache.commons.cli.*;
import org.apache.commons.cli.help.HelpFormatter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import output.ResultPrinter;

import java.awt.*;
import java.io.IOException;

public class Main {

    private static final Logger logger = LogManager.getLogger(Main.class);

    static void main(String[] args) {

        Options options = addOptions();
        CommandLine cmd = getCmd(options, args);
        checkArgs(cmd.getArgs());

        if (cmd.getArgs().length != 0) {
            Project project = new Project(args[0]);
            String outputFilename = cmd.getArgs()[1];
            ProjectMetricsAnalyzer mc = new ProjectMetricsAnalyzer(project, getThreads(cmd));
            mc.start();
            if (outputFilename.equals("str"))
                ResultPrinter.printString(mc);
            else
                ResultPrinter.printCSV(mc, outputFilename, ";");
        } else {
            EventQueue.invokeLater(() -> {
                try {
                    new GUI();
                } catch (Exception e) {
                    logger.error("Exception was thrown ", e);
                }
            });
        }
    }

    private static CommandLine getCmd(Options options, String[] args){
        CommandLineParser parser = new DefaultParser();
        HelpFormatter formatter = HelpFormatter.builder().setShowSince(false).get();
        CommandLine cmd = null;

        try {
            cmd = parser.parse(options, args);
        } catch (ParseException e) {
            logger.error(e.getMessage());
            try {
                formatter.printHelp("metrics-calculator [options] <projectDir> <outputFile|str>", "", options, "", false);
            } catch (IOException ioe) {
                logger.error("Could not print usage", ioe);
            }
            System.exit(1);
        }
        return cmd;
    }

    private static Options addOptions(){
        return new Options().addOption(Option.builder("t")
                .longOpt("threads")
                .hasArg()
                .argName("n")
                .desc("Number of analysis threads (default: number of processors, at most 4; 1 = sequential)")
                .get());
    }

    private static int getThreads(CommandLine cmd) {
        int defaultThreads = ProjectMetricsAnalyzer.DEFAULT_THREADS;
        if (!cmd.hasOption("t"))
            return defaultThreads;
        try {
            int threads = Integer.parseInt(cmd.getOptionValue("t"));
            if (threads >= 1)
                return threads;
        } catch (NumberFormatException ignored) {
        }
        logger.error("Invalid thread count '{}', using {}", cmd.getOptionValue("t"), defaultThreads);
        return defaultThreads;
    }

    private static void checkArgs(String[] argv){
        if(argv.length != 0 && argv.length != 2){
            logger.error("Error - Missing arguments");
            System.exit(0);
        }
    }
}
