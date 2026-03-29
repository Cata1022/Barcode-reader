import Types.{Bit, Digit, Even, Odd, NoParity, One, Parity, Pixel, Str, Zero}
import scala.collection.immutable

object Decoder {

  def toBit(s: Char): Bit = if (s == '0') Zero else One
  def toBit(s: Int): Bit = if (s == 0) Zero else One


  def complement(c: Bit): Bit = if (c == Zero) One else Zero


  val LStrings: List[String] = List("0001101", "0011001", "0010011", "0111101", "0100011",
    "0110001", "0101111", "0111011", "0110111", "0001011")

  // codificări L
  val leftOddList: List[List[Bit]] = LStrings.map(_.toList.map(toBit))

  // codificări R
  val rightList: List[List[Bit]] = leftOddList.map(_.map(complement))

  // codificări  G
  val leftEvenList: List[List[Bit]] = rightList.map(_.reverse)
  

  def group[A](l: List[A]): List[List[A]] = {
    l.foldRight(List.empty[List[A]])((elem, acc) =>
      if (acc.isEmpty || acc.head.head != elem) List(elem) :: acc
      else (elem :: acc.head) :: acc.tail)
  }


  def runLength[A](l: List[A]): List[(Int, A)] = {
    group(l).map(list => (list.size, list.head))
  }
  
  case class RatioInt(n: Int, d: Int) extends Ordered[RatioInt] {
    require(d != 0, "Denominator cannot be zero")
    private val gcd = BigInt(n).gcd(BigInt(d)).toInt
    val a = n / gcd // numărător
    val b = d / gcd // numitor

    override def toString: String = s"$a/$b"

    override def equals(obj: Any): Boolean = obj match {
      case that: RatioInt => this.a.abs == that.a.abs &&
        this.b.abs == that.b.abs &&
        this.a.sign * this.b.sign == that.a.sign * that.b.sign
      case _ => false
    }

    def -(other: RatioInt): RatioInt =
      RatioInt(a * other.b - other.a * b, b * other.b)
    def +(other: RatioInt): RatioInt =
      RatioInt(a * other.b + other.a * b, b * other.b)
    def *(other: RatioInt): RatioInt =
      RatioInt(a * other.a, b * other.b)
    def /(other: RatioInt): RatioInt =
      RatioInt(a * other.b, b * other.a)

    def compare(other: RatioInt): Int = {
      if (this.equals(other)) 0
      else if (this.-(other).a * this.-(other).b < 0) -1
      else 1
    }
  }
  
  def scaleToOne[A](l: List[(Int, A)]): List[(RatioInt, A)] = {
    val totalBits = l.map(_._1).sum
    l.map(bits => (RatioInt(bits._1, totalBits), bits._2))
  }

  def scaledRunLength(l: List[(Int, Bit)]): (Bit, List[RatioInt]) =
    (l.head._2, scaleToOne(l).map(_._1))
  
  def toParities(s: Str): List[Parity] =
    s.map(c => if (c == 'G') Even else Odd)
  
  val PStrings: List[String] = List("LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG",
    "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL")

  val leftParityList: List[List[Parity]] = PStrings.map(_.toList).map(toParities)

  type SRL = (Bit, List[RatioInt])

  val leftOddSRL: List[SRL] = leftOddList.map(runLength).map(scaledRunLength)

  val leftEvenSRL: List[SRL] = leftEvenList.map(runLength).map(scaledRunLength)

  val rightSRL: List[SRL] = rightList.map(runLength).map(scaledRunLength)


  def distance(l1: SRL, l2: SRL): RatioInt = {
    if (l1._1 != l2._1) RatioInt(100, 1)
    else l1._2.zip(l2._2)
        .map(ratios => ratios._1.-(ratios._2))
        .map(ratio => RatioInt(ratio.a.abs, ratio.b.abs))
        .foldLeft(RatioInt(0, 1))(_.+(_))
  }


  def bestMatch(SRL_Codes: List[SRL], digitCode: SRL): (RatioInt, Digit) = {
    val distances = SRL_Codes.map(distance(_, digitCode))
    (distances.min, distances.indexOf(distances.min))
  }


  def bestLeft(digitCode: SRL): (Parity, Digit) = {
    val oddMatch = bestMatch(leftOddSRL, digitCode)
    val evenMatch = bestMatch(leftEvenSRL, digitCode)

    if (oddMatch._1.compare(evenMatch._1) <= 0) (Odd, oddMatch._2)
    else (Even, evenMatch._2)
  }


  def bestRight(digitCode: SRL): (Parity, Digit) =
    (NoParity, bestMatch(rightSRL, digitCode)._2)

  def chunkWith[A](f: List[A] => (List[A], List[A]))(l: List[A]): List[List[A]] = {
    l match {
      case Nil => Nil
      case _ =>
        val (h, t) = f(l)
        h :: chunkWith(f)(t)
    }
  }
  
  def chunksOf[A](n: Int)(l: List[A]): List[List[A]] =
    chunkWith((l: List[A]) => l.splitAt(n))(l)


  def findLast12Digits(rle: List[(Int, Bit)]): List[(Parity, Digit)] = {
    if (rle.size != 59) List.empty[(Parity, Digit)]
    else {
      val leftSRLs = chunksOf(4)(rle.drop(3).take(24)).map(scaledRunLength)
      val rightSRLs = chunksOf(4)(rle.drop(32).take(24)).map(scaledRunLength)

      leftSRLs.map(bestLeft).concat(rightSRLs.map(bestRight))
    }
  }


  def firstDigit(l: List[(Parity, Digit)]): Option[Digit] = {
    val digit = leftParityList.indexOf(l.take(6).map(_._1))
    if (digit != -1) Some(digit)
    else None
  }


  def checkDigit(l: List[Digit]): Digit =
    (10 - l.zipWithIndex.map((digit, idx) => if (idx % 2 == 1) 3 * digit else digit).sum % 10) % 10


  def verifyCode(code: List[(Parity, Digit)]): Option[String] = {
    if (code.size != 13) None
    else {
      val first = firstDigit(code.tail)
      first match {
        case None => None
        case Some(digit) =>
          val check = checkDigit(digit :: code.tail.take(11).map(_._2))
          if (check != code.drop(12).head._2) None
          else Some((digit :: code.tail.map(_._2)).mkString)
      }
    }
  }


  def solve(rle: List[(Int, Bit)]): Option[String] = {
    verifyCode((NoParity, 0) :: findLast12Digits(rle)) match {
      case None => None
      case Some(code) => Some(code)
    }
  }
  
  def checkRow(row: List[Pixel]): List[List[(Int, Bit)]] = {
    val rle = runLength(row);

    def condition(sl: List[(Int, Pixel)]): Boolean = {
      if (sl.isEmpty) false
      else if (sl.size < 59) false
      else sl.head._2 == 1 &&
        sl.head._1 == sl.drop(2).head._1 &&
        sl.drop(56).head._1 == sl.drop(58).head._1
    }

    rle.sliding(59, 1)
      .filter(condition)
      .toList
      .map(_.map(pair => (pair._1, toBit(pair._2))))
  }
}