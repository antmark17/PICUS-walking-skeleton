package it.picus.requests.api;

import it.picus.matching.api.ProposalRecipient;
import java.util.List;

public interface ProviderActivityUseCases {
    List<CompletedActivityView> listForBanco(ProposalRecipient recipient, ActivityPeriod period);
    List<CompletedActivityView> listMine(ActivityPeriod period);
    ProviderWorkloadView workloadForBanco(ProposalRecipient recipient);
    ProviderWorkloadView myWorkload();
}
