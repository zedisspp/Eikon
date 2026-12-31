package app.eikon.editor

internal enum class AdjustKind(val label: String) {
    BASICO("Básico"), NIVEIS("Níveis"), CURVAS("Curvas"), EXPOSICAO("Exposição"),
    POSTERIZAR("Posterizar"), LIMIAR("Limiar"), INVERTER("Inverter"),
    CINZA("Cinza"), SEPIA("Sépia"), COLORIZAR("Colorizar"),
    MAPA("Mapa de degradê"), DUOTOM("Duotom"), SELETIVA("Cor seletiva"),
    SUBSTITUIR("Substituir cor"), AUTO_TOM("Tom automático"),
    AUTO_COR("Cor automática"), CLARIDADE("Claridade"),
    NEVOA("Remover névoa")
}
