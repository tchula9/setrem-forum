package br.com.setrem.forum.data

/**
 * Ids determinísticos das notificações: um documento por evento, então o mesmo evento nunca gera
 * duas notificações. Precisam ser IGUAIS aos que o firestore.rules espera (expectedNotificationId).
 * Ao desfazer o evento (descurtir, desmarcar/trocar a solução), o remetente apaga a notificação
 * no mesmo lote para que o id possa ser usado de novo.
 */
object NotificationIds {
    /** [replyId] = id da resposta criada (é único, nunca colide). */
    fun reply(replyId: String) = "REPLY_$replyId"

    fun like(postId: String, fromUid: String) = "LIKE_${postId}_$fromUid"

    /** [replyId] = id da resposta marcada como solução. */
    fun solution(replyId: String) = "SOLUTION_$replyId"
}
