import Link from "next/link";

export default function Home() {
  return (
    <section className="home-intro">
      <h1>Coreografías sobre tus canciones</h1>
      <p className="muted">
        Marca el tiempo de una canción de YouTube, dibuja los pasos vistos desde arriba y practícalos con la app.
      </p>
      <p>
        <Link className="button button-primary" href="/crear">
          Crear una coreografía
        </Link>
      </p>
    </section>
  );
}
