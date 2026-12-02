package com.thatguycy.worlddynamicsengine.manager.text;

/** 一条生成的描述及用于复现该描述的随机种子。 */
public record TynanGeneratedText(
        String text,
        long seed,
        String language,
        String taleId,
        String carrierId,
        String mode,
        boolean usedTale) {
}
