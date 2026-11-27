package tech.bassoum.malitrans.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Horloge réglable pour les tests : permet de se placer avant, pendant ou après un trajet.
 */
public class HorlogeTest extends Clock {

    private final ZoneId zone = ZoneId.systemDefault();
    private Instant instant;

    public HorlogeTest(LocalDateTime depart) {
        regler(depart);
    }

    public void regler(LocalDateTime dateHeure) {
        this.instant = dateHeure.atZone(zone).toInstant();
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zoneId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Instant instant() {
        return instant;
    }
}
