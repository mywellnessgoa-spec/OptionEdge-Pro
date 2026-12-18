package com.optionedge.pro;

import org.json.JSONObject;

/** Publishes the persisted selection to the existing review screen. */
final class AiReviewViewModel {
  interface Observer {
    void changed(AiReviewRepository.Review review);
  }

  private final AiReviewRepository repository;
  private final Observer observer;

  AiReviewViewModel(AiReviewRepository repository, Observer observer) {
    this.repository=repository;
    this.observer=observer;
  }

  AiReviewRepository.Review importPlan(JSONObject plan,String basketId) throws Exception {
    AiReviewRepository.Review state=repository.importPlan(plan,basketId);
    observer.changed(state);
    return state;
  }

  boolean open(String basketId) throws Exception {
    AiReviewRepository.Review state=basketId==null?repository.selected():repository.load(basketId);
    if(state==null)return false;
    observer.changed(state);
    return true;
  }
}
