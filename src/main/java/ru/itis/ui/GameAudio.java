package ru.itis.ui;

import ru.itis.game.*;

import javax.sound.sampled.*;
import java.io.IOException;
import java.net.URL;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class GameAudio implements AutoCloseable {

    public static final int DEFAULT_MUSIC_VOLUME = 36;
    public static final int DEFAULT_EFFECTS_VOLUME = 65;
    private static final Logger LOGGER = Logger.getLogger(GameAudio.class.getName());
    private final ExecutorService playback = Executors.newSingleThreadExecutor(action -> {
        Thread thread = new Thread(action, "riftbound-audio");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Sound, Clip> clips = new EnumMap<>(Sound.class);
    private final Set<Sound> unavailable = EnumSet.noneOf(Sound.class);
    private Sound music;
    private int musicVolume = DEFAULT_MUSIC_VOLUME;
    private int effectsVolume = DEFAULT_EFFECTS_VOLUME;
    private MatchState previousState;
    private UnitType playerCharacter;

    public void showMenu() {
        previousState = null;
        playerCharacter = null;
        playback.execute(() -> {
            for (Map.Entry<Sound, Clip> entry : clips.entrySet()) {
                Sound sound = entry.getKey();
                if (!isMusic(sound) && sound != Sound.CLICK) {
                    entry.getValue().stop();
                }
            }
        });
        playMusic(Sound.MENU);
    }

    public void startMatch(UnitType character) {
        previousState = null;
        playerCharacter = character;
        playMusic(Sound.FOREST);
    }

    public void playClick() {
        playEffect(Sound.CLICK);
    }

    public void setMusicVolume(int volume) {
        playback.execute(() -> {
            musicVolume = volume;
            updateMusic();
        });
    }

    public void setEffectsVolume(int volume) {
        playback.execute(() -> {
            effectsVolume = volume;
            for (Map.Entry<Sound, Clip> entry : clips.entrySet()) {
                if (!isMusic(entry.getKey())) {
                    updateEffectVolume(entry.getValue());
                }
            }
        });
    }

    public void updateMatch(MatchState state) {
        MatchState previous = previousState;
        previousState = state;
        if (state.getResult() != MatchResult.IN_PROGRESS) {
            if (previous == null || previous.getResult() == MatchResult.IN_PROGRESS) {
                if (previous != null) {
                    playBasicAttacks(previous, state);
                }
                playMusic(null);
                if (state.getResult() != MatchResult.DRAW) {
                    playEffect(isWinningPlayer(state.getResult()) ? Sound.WIN : Sound.LOSE);
                }
            }
            return;
        }
        if (previous == null || previous.getPhase() != state.getPhase()) {
            playMusic(state.getPhase() == MatchPhase.DEVELOPMENT ? Sound.FOREST : Sound.ARENA);
            if (previous != null) {
                playBasicAttacks(previous, state);
            }
            return;
        }
        playMatchEffects(previous, state);
    }

    @Override
    public void close() {
        playback.execute(() -> {
            for (Clip clip : clips.values()) {
                clip.close();
            }
        });
        playback.shutdown();
    }

    private void playMatchEffects(MatchState previous, MatchState state) {
        if (state.getSafeZoneInset() > previous.getSafeZoneInset()) {
            playEffect(Sound.ZONE);
        }
        boolean riftWasVisible = previous.getGoldenRiftPosition().isPresent();
        boolean riftIsVisible = state.getGoldenRiftPosition().isPresent();
        if (riftWasVisible != riftIsVisible) {
            playEffect(riftIsVisible ? Sound.RIFT_OPEN : Sound.RIFT_CAPTURE);
        }
        playCombatEffects(previous, state);
    }

    private void playCombatEffects(MatchState previous, MatchState state) {
        if (state.getTyrantStrideCooldownSeconds() > previous.getTyrantStrideCooldownSeconds()) {
            playEffect(Sound.ABILITY);
        }
        for (UnitType character : UnitType.values()) {
            if (!previous.hasCharacter(character) || !state.hasCharacter(character)) {
                continue;
            }
            if (state.getRemainingAbilityCooldownSeconds(character) > previous.getRemainingAbilityCooldownSeconds(character)) {
                playEffect(Sound.ABILITY);
            }
            if (previous.getCurrentHp(character) == 0 && state.getCurrentHp(character) > 0) {
                playEffect(Sound.RESPAWN);
            }
        }
        if (!playBasicAttacks(previous, state) && lostHealth(previous, state)) {
            playEffect(Sound.HIT);
        }
        if (playerCharacter != null && previous.hasCharacter(playerCharacter) && state.hasCharacter(playerCharacter)
                && state.getPlayerProgress(playerCharacter).gold() < previous.getPlayerProgress(playerCharacter).gold()) {
            playEffect(Sound.BUY);
        }
    }

    private boolean playBasicAttacks(MatchState previous, MatchState state) {
        boolean playedAttack = false;
        int lastNumber = previous.getLastAttackNumber();
        for (AttackEvent event : state.getRecentAttacks()) {
            if (event.getNumber() > lastNumber) {
                playEffect(attackSound(event.getAttacker().orElse(null)));
                playedAttack = true;
            }
        }
        return playedAttack;
    }

    private Sound attackSound(UnitType attacker) {
        if (attacker == null) {
            return Sound.MONSTER_ATTACK;
        }
        return switch (attacker) {
            case KAEL -> Sound.KAEL_ATTACK;
            case LYRA -> Sound.LYRA_ATTACK;
            case EIRA -> Sound.EIRA_ATTACK;
            case MORGAT -> Sound.MORGAT_ATTACK;
        };
    }

    private boolean lostHealth(MatchState previous, MatchState state) {
        for (UnitType character : UnitType.values()) {
            if (previous.hasCharacter(character) && state.hasCharacter(character)
                    && previous.getCurrentHp(character) - state.getCurrentHp(character) >= 3) {
                return true;
            }
        }

        List<NeutralMonsterState> oldMonsters = previous.getNeutralMonsterStates();
        List<NeutralMonsterState> newMonsters = state.getNeutralMonsterStates();
        int count = Math.min(oldMonsters.size(), newMonsters.size());
        for (int index = 0; index < count; index++) {
            if (oldMonsters.get(index).currentHp() > newMonsters.get(index).currentHp()) {
                return true;
            }
        }
        return false;
    }

    private boolean isWinningPlayer(MatchResult result) {
        return (result == MatchResult.HEROES_WIN && playerCharacter != UnitType.MORGAT)
                || (result == MatchResult.MORGAT_WINS && playerCharacter == UnitType.MORGAT);
    }

    private void playMusic(Sound sound) {
        playback.execute(() -> {
            if (music != sound) {
                Clip current = clips.get(music);
                if (current != null) {
                    current.stop();
                    current.setFramePosition(0);
                }
                music = sound;
            }
            updateMusic();
        });
    }

    private void updateMusic() {
        if (music == null) {
            return;
        }
        Clip clip = musicVolume == 0 ? clips.get(music) : findClip(music);
        if (clip == null) {
            return;
        }
        if (musicVolume == 0) {
            clip.stop();
        } else {
            changeVolume(clip, musicVolume);
            if (!clip.isRunning()) {
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
        }
    }

    private void playEffect(Sound sound) {
        playback.execute(() -> {
            if (effectsVolume == 0) {
                return;
            }
            Clip clip = findClip(sound);
            if (clip != null && !clip.isRunning()) {
                updateEffectVolume(clip);
                clip.setFramePosition(0);
                clip.start();
            }
        });
    }

    private boolean isMusic(Sound sound) {
        return sound == Sound.MENU || sound == Sound.FOREST || sound == Sound.ARENA;
    }

    private void updateEffectVolume(Clip clip) {
        if (effectsVolume == 0) {
            clip.stop();
        } else {
            changeVolume(clip, effectsVolume);
        }
    }

    private void changeVolume(Clip clip, int volume) {
        if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float decibels = (float) (20 * Math.log10(volume / 100.0));
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), decibels)));
        }
    }

    private Clip findClip(Sound sound) {
        if (unavailable.contains(sound)) {
            return null;
        }
        Clip clip = clips.get(sound);
        if (clip != null) {
            return clip;
        }
        try {
            clip = openClip(sound.file);
            clips.put(sound, clip);
            return clip;
        } catch (IOException | UnsupportedAudioFileException | LineUnavailableException |
                 IllegalArgumentException exception) {
            unavailable.add(sound);
            LOGGER.log(Level.FINE, "Could not open sound " + sound.file, exception);
            return null;
        }
    }

    private Clip openClip(String file) throws IOException, UnsupportedAudioFileException, LineUnavailableException {
        URL resource = GameAudio.class.getResource("/audio/" + file);
        if (resource == null) {
            throw new IOException("Sound resource is missing: " + file);
        }
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(resource)) {
            Clip clip = AudioSystem.getClip();
            try {
                clip.open(stream);
                return clip;
            } catch (IOException | LineUnavailableException | IllegalArgumentException exception) {
                clip.close();
                throw exception;
            }
        }
    }

    private enum Sound {
        MENU("menu.wav"), FOREST("forest.wav"), ARENA("arena.wav"), CLICK("click.wav"), HIT("hit.wav"),
        ABILITY("ability.wav"), RIFT_OPEN("rift-open.wav"), RIFT_CAPTURE("rift-capture.wav"), ZONE("zone.wav"),
        BUY("buy.wav"), RESPAWN("respawn.wav"), WIN("win.wav"), LOSE("lose.wav"),
        KAEL_ATTACK("kael-attack.wav"), LYRA_ATTACK("lyra-attack.wav"), EIRA_ATTACK("eira-attack.wav"),
        MORGAT_ATTACK("morgat-attack.wav"), MONSTER_ATTACK("monster-attack.wav");

        private final String file;

        Sound(String file) {
            this.file = file;
        }
    }
}
