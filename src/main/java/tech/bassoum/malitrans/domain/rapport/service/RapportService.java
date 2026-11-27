package tech.bassoum.malitrans.domain.rapport.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.billetterie.repository.BilletRepository;
import tech.bassoum.malitrans.domain.paiement.enums.TypePaiement;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.paiement.repository.VersementRepository;
import tech.bassoum.malitrans.domain.rapport.dto.EcartCaisseDto;
import tech.bassoum.malitrans.domain.rapport.dto.RapportRecettesDto;
import tech.bassoum.malitrans.domain.rapport.dto.RapportRecettesDto.RecetteAgentDto;
import tech.bassoum.malitrans.domain.rapport.dto.RapportRecettesDto.RecetteLigneDto;
import tech.bassoum.malitrans.shared.exception.BusinessException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RapportService {

    private final PaiementRepository paiementRepository;
    private final BilletRepository billetRepository;
    private final VersementRepository versementRepository;

    @Transactional(readOnly = true)
    public RapportRecettesDto recettesDuJour(LocalDate date) {
        LocalDateTime debut = date.atStartOfDay();
        LocalDateTime fin = date.plusDays(1).atStartOfDay();

        // Agrégation par agent : une ligne SQL par (agent, type de paiement)
        Map<Long, long[]> nombres = new LinkedHashMap<>();
        Map<Long, double[]> montants = new LinkedHashMap<>();
        Map<Long, String> noms = new LinkedHashMap<>();
        for (Object[] l : paiementRepository.recettesParAgent(debut, fin, StatutBillet.ANNULE)) {
            Long agentId = (Long) l[0];
            noms.putIfAbsent(agentId, agentId != null ? l[1] + " " + l[2] : "Agent non renseigné");
            int i = l[3] == TypePaiement.BILLET ? 0 : 1;
            nombres.computeIfAbsent(agentId, k -> new long[2])[i] += ((Number) l[4]).longValue();
            montants.computeIfAbsent(agentId, k -> new double[2])[i] += ((Number) l[5]).doubleValue();
        }
        List<RecetteAgentDto> parAgent = noms.keySet().stream().map(id -> {
            long[] n = nombres.get(id);
            double[] m = montants.get(id);
            return new RecetteAgentDto(id, noms.get(id), n[0], m[0], n[1], m[1], m[0] + m[1]);
        }).toList();

        List<RecetteLigneDto> parLigne = billetRepository.recettesParLigne(debut, fin, StatutBillet.VALIDE).stream()
                .map(l -> new RecetteLigneDto((String) l[0], (String) l[1],
                        ((Number) l[2]).longValue(), ((Number) l[3]).doubleValue()))
                .toList();

        long nbBillets = parAgent.stream().mapToLong(RecetteAgentDto::nombreBillets).sum();
        double mtBillets = parAgent.stream().mapToDouble(RecetteAgentDto::montantBillets).sum();
        long nbAbonnements = parAgent.stream().mapToLong(RecetteAgentDto::nombreAbonnements).sum();
        double mtAbonnements = parAgent.stream().mapToDouble(RecetteAgentDto::montantAbonnements).sum();
        Object[] annules = billetRepository.totalParStatut(debut, fin, StatutBillet.ANNULE).get(0);

        return new RapportRecettesDto(date, mtBillets + mtAbonnements, nbBillets, mtBillets, nbAbonnements, mtAbonnements,
                ((Number) annules[0]).longValue(), ((Number) annules[1]).doubleValue(), parAgent, parLigne);
    }

    @Transactional(readOnly = true)
    public List<EcartCaisseDto> ecarts(LocalDate du, LocalDate au) {
        if (au.isBefore(du)) {
            throw new BusinessException("La date de fin doit être postérieure ou égale à la date de début.");
        }
        return versementRepository.ecartsEntre(du.atStartOfDay(), au.plusDays(1).atStartOfDay()).stream()
                .map(v -> new EcartCaisseDto(
                        v.getService().getId(),
                        v.getService().getReceveur().getId(),
                        v.getService().getReceveur().getPrenom() + " " + v.getService().getReceveur().getNom(),
                        v.getDateVersement(),
                        v.getMontantAttendu(),
                        v.getMontantRemis(),
                        v.getEcart(),
                        v.getCommentaire(),
                        v.getRecuPar().getPrenom() + " " + v.getRecuPar().getNom()))
                .toList();
    }
}
