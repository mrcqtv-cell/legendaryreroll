package com.pixelclub.reroll;

import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.pokemon.Pokemon;
import org.bukkit.entity.Player;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public class RerollLogger {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final File logFile;
    private final Logger serverLogger;

    public RerollLogger(LegendaryRerollPlugin plugin) {
        serverLogger = plugin.getLogger();
        File logsDir = new File(plugin.getDataFolder(), "logs");
        if (!logsDir.exists()) logsDir.mkdirs();
        logFile = new File(logsDir, "reroll-transactions.log");
    }

    // -----------------------------------------------------------------------
    // Public log methods
    // -----------------------------------------------------------------------

    public void logSuccess(Player player,
                           List<Pokemon> sacrificed,
                           RerollConfig config,
                           String outputSpecies,
                           int outputLevel,
                           boolean outputShiny,
                           Map<Stat, Integer> outputIvs,
                           String bracketName,
                           double moneyCost) {

        StringBuilder sb = new StringBuilder();
        sb.append("[SUCCESS] ");
        sb.append("Player=").append(player.getName())
          .append(" (").append(player.getUniqueId()).append(") | ");
        sb.append("Bracket=").append(bracketName).append(" | ");
        sb.append("Sacrificed=");
        for (int i = 0; i < sacrificed.size(); i++) {
            Pokemon p = sacrificed.get(i);
            String species = CobblemonBridge.getSpeciesName(p);
            int level = CobblemonBridge.getLevel(p);
            boolean shiny = CobblemonBridge.isShiny(p);
            int pts = config.getPointsForSpecies(species);
            Map<Stat, Integer> ivs = CobblemonBridge.getIvs(p);
            sb.append(species)
              .append("(Lv").append(level)
              .append(shiny ? ",✨" : "")
              .append(",pts=").append(pts)
              .append(",ivs=").append(formatIvs(ivs))
              .append(")");
            if (i < sacrificed.size() - 1) sb.append("+");
        }
        sb.append(" | ");
        sb.append("Output=").append(outputSpecies)
          .append(" Lv").append(outputLevel)
          .append(outputShiny ? " ✨Shiny" : "")
          .append(" ivs=").append(outputIvs != null ? formatIvs(outputIvs) : "N/A")
          .append(" | ");
        sb.append("Cost=$").append((long) moneyCost);

        write(sb.toString());
    }

    public void logFailure(Player player, String reason) {
        write("[FAILURE] Player=" + player.getName()
                + " (" + player.getUniqueId() + ") | Reason=" + reason);
    }

    public void logCandidateReroll(Player player, double cost, int attempt, int maxPerSession) {
        String limitStr = maxPerSession > 0 ? String.valueOf(maxPerSession) : "∞";
        write("[CANDIDATE_REROLL] Player=" + player.getName()
                + " (" + player.getUniqueId() + ")"
                + " | Cost=$" + (long) cost
                + " | Attempt=" + attempt + "/" + limitStr);
    }

    public void logReset(Player player) {
        write("[RESET] Player=" + player.getName() + " (" + player.getUniqueId() + ") | Reset selections");
    }

    // -----------------------------------------------------------------------
    // Internal helpers
    // -----------------------------------------------------------------------

    private String formatIvs(Map<Stat, Integer> ivs) {
        if (ivs == null || ivs.isEmpty()) return "?/?/?/?/?/?";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Stat, Integer> e : ivs.entrySet()) {
            if (sb.length() > 0) sb.append("/");
            sb.append(e.getValue());
        }
        return sb.toString();
    }

    private void write(String message) {
        String line = "[" + LocalDateTime.now().format(TIMESTAMP) + "] " + message;
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(logFile, true))) {
            writer.write(line);
            writer.newLine();
        } catch (IOException e) {
            serverLogger.warning("[RerollLogger] Failed to write to log file: " + e.getMessage());
        }
    }
}
