package xyz.wagyourtail.jsmacros.client.api.classes;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * @author Etheradon
 * @since 1.8.4
 */
public class FakeServerCommandSource extends CommandSourceStack {

    private final SuggestionContext source;

    public FakeServerCommandSource(SuggestionContext source, LocalPlayer player) {
        super(null, player.position(), player.getRotationVector(), null,
                PermissionSet.ALL_PERMISSIONS, null, player);
        this.source = source;
    }

    public Collection<String> getSelectedEntities() {
        return source.selectedEntities();
    }

    public Collection<String> getCustomTabSuggestions() {
        return source.customTabSuggestions();
    }

    public Collection<String> getOnlinePlayerNames() {
        return source.onlinePlayerNames();
    }

    public Collection<String> getAllTeams() {
        return source.allTeams();
    }

    public Stream<Identifier> getAvailableSounds() {
        return source.availableSounds();
    }

    public CompletableFuture<Suggestions> customSuggestion(CommandContext<?> context) {
        return source.customSuggestion(context);
    }

    public Collection<SuggestionContext.TextCoordinates> getRelevantCoordinates() {
        return source.relevantCoordinates();
    }

    public Collection<SuggestionContext.TextCoordinates> getAbsoluteCoordinates() {
        return source.absoluteCoordinates();
    }

    @Override
    public Set<ResourceKey<Level>> levels() {
        return source.levels();
    }

    public RegistryAccess registryAccess() {
        return Minecraft.getInstance().getConnection().registryAccess();
    }

    @Override
    public HolderLookup.Provider holderLookups() {
        return source.holderLookups();
    }

    @Override
    public void sendSuccess(Supplier<Component> feedbackSupplier, boolean broadcastToOps) {
        Minecraft.getInstance().player.sendSystemMessage(feedbackSupplier.get());
    }

}
